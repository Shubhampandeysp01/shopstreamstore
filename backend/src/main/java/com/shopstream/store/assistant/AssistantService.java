package com.shopstream.store.assistant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shopstream.store.catalog.ProductDto;
import com.shopstream.store.common.ApiException;
import com.shopstream.store.common.ProviderException;
import com.shopstream.store.order.OrderDto;
import com.shopstream.store.order.PlaceOrderRequest;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AssistantService {
    private static final String SYSTEM_PROMPT = """
            You are the friendly ShopStream shopping assistant. Help customers find products or prepare an order.
            For a product search or recommendation, call searchProducts with the customer's intent.
            For a specific product, call getProduct using a real product ID obtained from tools.
            For accessories or alternatives use getRelated with COMPLEMENT or SIMILAR.
            Pass function arguments as ordinary JSON values, for example {"query":"morning coffee ritual"}.
            Product IDs, prices, and stock must always come from tool responses. Never invent a product or price.
            When a customer asks to purchase, collect the email and requested product IDs and quantities.
            If you do not know a product ID, search first. Ask the customer for their email if missing.
            Once you have these details call prepareOrder. Never claim an order was placed from a preview.
            The app handles explicit confirmation and order placement separately. Keep replies short.
            """;
    private static final String TOOL_DEFINITIONS = """
            [
              {"type":"function","function":{"name":"searchProducts","description":"Find products by natural-language shopping intent","parameters":{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}}},
              {"type":"function","function":{"name":"getProduct","description":"Read live product details, price and availability","parameters":{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}}},
              {"type":"function","function":{"name":"getRelated","description":"Find accessories or alternatives for an existing product","parameters":{"type":"object","properties":{"id":{"type":"string"},"type":{"type":"string","enum":["SIMILAR","COMPLEMENT"]}},"required":["id","type"]}}},
              {"type":"function","function":{"name":"prepareOrder","description":"Prepare an order preview for explicit customer confirmation. This does not place an order.","parameters":{"type":"object","properties":{"customerEmail":{"type":"string"},"lines":{"type":"array","items":{"type":"object","properties":{"productId":{"type":"string"},"quantity":{"type":"integer","minimum":1}},"required":["productId","quantity"]}}},"required":["customerEmail","lines"]}}}
            ]
            """;
    private static final Set<String> CONFIRMATIONS = Set.of("yes", "yes place it", "yes place the order",
            "confirm", "confirm order", "place it", "place order", "place the order", "yes confirm", "confirmed");
    private static final Set<String> CANCELLATIONS = Set.of("cancel", "cancel order", "no", "no thanks", "cancel it");

    private final ChatGateway gateway;
    private final StorefrontApiClient storefront;
    private final ObjectMapper mapper;
    private final Validator validator;
    private final JsonNode tools;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public record ToolActivity(String name, String detail) {}
    public record PreviewLine(String productId, String productName, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}
    public record PendingOrder(String confirmationToken, String customerEmail, List<PreviewLine> lines, BigDecimal subtotal) {}
    public record Response(String text, List<ToolActivity> toolCalls, List<ProductDto> suggestedProducts,
                           PendingOrder pendingOrder, OrderDto order) {}

    private static class Session {
        final List<JsonNode> history = new ArrayList<>();
        Pending pending;
        OrderDto lastOrder;
        String lastConfirmationToken;
        volatile Instant lastActive = Instant.now();
    }

    private static class Pending {
        final PendingOrder preview;
        final PlaceOrderRequest request;
        final String key = UUID.randomUUID().toString();
        boolean attempted;
        Pending(PendingOrder preview, PlaceOrderRequest request) { this.preview = preview; this.request = request; }
    }

    public AssistantService(ChatGateway gateway, StorefrontApiClient storefront, ObjectMapper mapper, Validator validator) {
        this.gateway = gateway;
        this.storefront = storefront;
        this.mapper = mapper;
        this.validator = validator;
        try {
            tools = mapper.readTree(TOOL_DEFINITIONS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public Response chat(String sessionId, String message, String confirmationToken, String action) {
        Session session = sessions.computeIfAbsent(sessionId, ignored -> new Session());
        synchronized (session) {
            session.lastActive = Instant.now();
            String normalized = message.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").strip();
            boolean confirming = "CONFIRM".equals(action) || CONFIRMATIONS.contains(normalized);
            if (confirming) return confirm(session, confirmationToken, action);
            if ("CANCEL".equals(action) || CANCELLATIONS.contains(normalized)) {
                session.pending = null;
                return simple("Order preview cancelled. You can continue shopping.");
            }
            session.pending = null; // Any new request invalidates an older preview.
            session.lastOrder = null;
            session.lastConfirmationToken = null;
            if (!gateway.configured()) throw unavailable();
            try {
                return converse(session, message);
            } catch (ProviderException e) {
                throw unavailable();
            }
        }
    }

    private Response converse(Session session, String message) {
        List<JsonNode> conversation = new ArrayList<>();
        conversation.add(message("system", SYSTEM_PROMPT));
        conversation.addAll(session.history);
        conversation.add(message("user", message));

        Map<String, ProductDto> suggestions = new LinkedHashMap<>();
        List<ToolActivity> activity = new ArrayList<>();
        String answer = "How can I help you find something today?";
        for (int round = 0; round < 5; round++) {
            JsonNode modelMessage = gateway.complete(conversation, tools);
            JsonNode calls = modelMessage.path("tool_calls");
            if (!calls.isArray() || calls.isEmpty()) {
                String content = modelMessage.path("content").asText("").strip();
                if (!content.isBlank()) answer = content;
                if (!suggestions.isEmpty()) {
                    answer = "Here are the products I found in the catalog. Select a product or tell me what you would like to order.";
                }
                break;
            }
            conversation.add(modelMessage);
            int count = 0;
            for (JsonNode call : calls) {
                if (++count > 8) throw new ProviderException("Too many tools in one message.");
                String name = call.path("function").path("name").asText();
                JsonNode arguments = call.path("function").path("arguments");
                JsonNode result;
                try {
                    JsonNode parsed = arguments.isTextual() ? mapper.readTree(arguments.asText()) : arguments;
                    result = execute(name, unwrapArguments(parsed), session, suggestions, activity);
                } catch (ApiException | JsonProcessingException e) {
                    activity.add(new ToolActivity(name, "Request needs attention"));
                    result = mapper.valueToTree(Map.of("error", e.getMessage()));
                } catch (IllegalArgumentException e) {
                    result = mapper.valueToTree(Map.of("error", "Invalid tool arguments."));
                }
                ObjectNode toolMessage = message("tool", result.toString());
                toolMessage.put("tool_call_id", call.path("id").asText());
                toolMessage.put("name", name);
                conversation.add(toolMessage);
            }
            if (session.pending != null) {
                answer = "I've prepared your order using current catalog prices. Please confirm the summary below.";
                break;
            }
            if (round == 4) answer = suggestions.isEmpty() ? "Please try a more specific shopping question." :
                    "Here are the products I found. Which would you like to explore?";
        }
        conversation.add(message("assistant", answer));
        remember(session, conversation.subList(1, conversation.size()));
        return new Response(answer, List.copyOf(activity), List.copyOf(suggestions.values()),
                session.pending == null ? null : session.pending.preview, null);
    }

    private JsonNode execute(String name, JsonNode args, Session session, Map<String, ProductDto> suggestions,
                             List<ToolActivity> activity) {
        if (args == null || !args.isObject()) throw ApiException.badRequest("Tool arguments must be an object.");
        JsonNode result;
        switch (name) {
            case "searchProducts" -> {
                result = storefront.search(required(args, "query"));
                for (JsonNode item : result.path("results")) addProduct(item.path("product"), suggestions);
                activity.add(new ToolActivity(name, "Found " + result.path("results").size() + " catalog matches"));
                var compact = mapper.createObjectNode();
                compact.put("searchMode", result.path("searchMode").asText());
                var matches = compact.putArray("results");
                result.path("results").forEach(item -> matches.add(compactProduct(item.path("product"))));
                result = compact;
            }
            case "getProduct" -> {
                result = storefront.product(required(args, "id"));
                addProduct(result, suggestions);
                activity.add(new ToolActivity(name, "Checked live product details"));
            }
            case "getRelated" -> {
                String type = required(args, "type").toUpperCase(Locale.ROOT);
                if (!Set.of("SIMILAR", "COMPLEMENT").contains(type)) throw ApiException.badRequest("Invalid related type.");
                result = storefront.related(required(args, "id"), type);
                for (JsonNode item : result) addProduct(item.path("product"), suggestions);
                activity.add(new ToolActivity(name, "Found " + result.size() + " related products"));
                var matches = mapper.createArrayNode();
                result.forEach(item -> matches.add(compactProduct(item.path("product"))
                        .put("reason", item.path("reason").asText())));
                result = matches;
            }
            case "prepareOrder" -> {
                PlaceOrderRequest request = mapper.convertValue(args, PlaceOrderRequest.class);
                session.pending = preview(request);
                result = mapper.valueToTree(session.pending.preview);
                activity.add(new ToolActivity(name, "Prepared a live order summary"));
            }
            default -> throw ApiException.badRequest("This tool is not available.");
        }
        return result;
    }

    private Pending preview(PlaceOrderRequest request) {
        if (!validator.validate(request).isEmpty()) throw ApiException.badRequest("Provide a valid email and valid product quantities.");
        Map<String, Integer> quantities = new TreeMap<>();
        for (PlaceOrderRequest.Line line : request.lines()) {
            int count = quantities.merge(line.productId().strip(), line.quantity(), Integer::sum);
            if (count > 1000) throw ApiException.badRequest("Quantity per product must not exceed 1000.");
        }
        List<PreviewLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            ProductDto product = mapper.convertValue(storefront.product(entry.getKey()), ProductDto.class);
            int quantity = entry.getValue();
            if (quantity > product.stockLevel()) {
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        product.name() + " has only " + product.stockLevel() + " units available.");
            }
            BigDecimal total = product.price().multiply(BigDecimal.valueOf(quantity));
            lines.add(new PreviewLine(product.id(), product.name(), quantity, product.price(), total));
            subtotal = subtotal.add(total);
        }
        PlaceOrderRequest normalized = new PlaceOrderRequest(request.customerEmail().strip().toLowerCase(Locale.ROOT),
                quantities.entrySet().stream().map(item -> new PlaceOrderRequest.Line(item.getKey(), item.getValue())).toList());
        return new Pending(new PendingOrder(UUID.randomUUID().toString(), normalized.customerEmail(), lines, subtotal), normalized);
    }

    private Response confirm(Session session, String confirmationToken, String action) {
        Pending pending = session.pending;
        if (pending == null) {
            if (session.lastOrder != null && (confirmationToken == null || confirmationToken.equals(session.lastConfirmationToken))) {
                return placed(session.lastOrder);
            }
            return simple("There is no order waiting for confirmation. Ask me to prepare an order first.");
        }
        if ("CONFIRM".equals(action) && !pending.preview.confirmationToken().equals(confirmationToken)) {
            return new Response("That preview has expired. Please review the current order summary.",
                    List.of(), List.of(), pending.preview, null);
        }
        try {
            if (!pending.attempted) {
                Pending latest = preview(pending.request);
                if (!pending.preview.lines().equals(latest.preview.lines())) {
                    session.pending = latest;
                    return new Response("Product details changed. Please confirm the updated summary.",
                            List.of(), List.of(), latest.preview, null);
                }
                pending.attempted = true;
            }
            OrderDto order = mapper.convertValue(storefront.placeOrder(pending.request, pending.key), OrderDto.class);
            session.lastOrder = order;
            session.lastConfirmationToken = pending.preview.confirmationToken();
            session.pending = null;
            return placed(order);
        } catch (ProviderException e) {
            return new Response("I couldn't verify the order response. Confirm again to safely retry this same order.",
                    List.of(), List.of(), pending.preview, null);
        } catch (ApiException e) {
            if (e.status().is5xxServerError()) {
                return new Response("The store could not confirm the order. Please retry the same preview.",
                        List.of(), List.of(), pending.preview, null);
            }
            session.pending = null;
            return simple(e.getMessage());
        }
    }

    private void addProduct(JsonNode node, Map<String, ProductDto> suggestions) {
        if (node.isObject() && node.hasNonNull("id")) {
            ProductDto product = mapper.convertValue(node, ProductDto.class);
            suggestions.put(product.id(), product);
        }
    }

    private ObjectNode compactProduct(JsonNode product) {
        ObjectNode compact = mapper.createObjectNode();
        for (String field : List.of("id", "name", "price", "stockLevel", "status", "shortDescription")) {
            compact.set(field, product.path(field));
        }
        return compact;
    }

    // Some small local models wrap a primitive in a type/value object. Normalize before validation.
    private JsonNode unwrapArguments(JsonNode node) {
        if (node == null) return null;
        if (node.isObject()) {
            if (node.size() == 2 && node.has("type") && node.has("value")) return unwrapArguments(node.get("value"));
            ObjectNode normalized = mapper.createObjectNode();
            node.fields().forEachRemaining(entry -> normalized.set(entry.getKey(), unwrapArguments(entry.getValue())));
            return normalized;
        }
        if (node.isArray()) {
            var array = mapper.createArrayNode();
            node.forEach(item -> array.add(unwrapArguments(item)));
            return array;
        }
        return node;
    }

    private String required(JsonNode args, String name) {
        String value = args.path(name).asText("").strip();
        if (value.isBlank()) throw ApiException.badRequest("Missing " + name + ".");
        return value;
    }

    private ObjectNode message(String role, String text) {
        return mapper.createObjectNode().put("role", role).put("content", text);
    }

    private void remember(Session session, List<JsonNode> messages) {
        // Keep whole recent user turns so tool calls and their responses stay together.
        int first = 0;
        int turns = 0;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if ("user".equals(messages.get(i).path("role").asText()) && ++turns == 5) { first = i; break; }
        }
        List<JsonNode> recent = new ArrayList<>(messages.subList(first, messages.size()));
        session.history.clear();
        session.history.addAll(recent);
    }

    private Response placed(OrderDto order) {
        return new Response("Order " + order.orderNumber() + " is placed! You can view it in My orders.",
                List.of(new ToolActivity("placeOrder", "Order placed through the storefront API")), List.of(), null, order);
    }

    private Response simple(String text) { return new Response(text, List.of(), List.of(), null, null); }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ASSISTANT_UNAVAILABLE",
                "The shopping assistant is unavailable. You can still search and place orders in the storefront.");
    }

    @Scheduled(fixedDelay = 60000)
    public void expireSessions() {
        Instant expiry = Instant.now().minusSeconds(1800);
        sessions.entrySet().removeIf(entry -> entry.getValue().lastActive.isBefore(expiry));
    }
}
