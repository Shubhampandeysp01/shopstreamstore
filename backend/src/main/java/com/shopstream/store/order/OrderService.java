package com.shopstream.store.order;

import com.shopstream.store.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final OrderTransaction transaction;

    public OrderService(OrderRepository orders, OrderTransaction transaction) {
        this.orders = orders;
        this.transaction = transaction;
    }

    public OrderTransaction.Placement place(PlaceOrderRequest request, String rawKey) {
        String email = normalizeEmail(request.customerEmail());
        Map<String, Integer> quantities = new TreeMap<>();
        for (PlaceOrderRequest.Line line : request.lines()) {
            int total = quantities.merge(line.productId().strip(), line.quantity(), Integer::sum);
            if (total > 1000) throw ApiException.badRequest("Quantity per product must not exceed 1000.");
        }
        String key = rawKey == null || rawKey.isBlank() ? null : rawKey.strip();
        if (key != null && key.length() > 128) throw ApiException.badRequest("Idempotency key is too long.");
        String fingerprint = fingerprint(email, quantities);

        try {
            return transaction.place(email, quantities, key, fingerprint);
        } catch (DataIntegrityViolationException collision) {
            // A concurrent request may have committed the same unique key. This runs after rollback.
            OrderTransaction.Placement replay = transaction.replay(key, fingerprint);
            if (replay != null) return replay;
            throw collision;
        }
    }

    @Transactional(readOnly = true)
    public OrderDto detail(String id, String email) {
        CustomerOrder order;
        if (id.toUpperCase(Locale.ROOT).startsWith("SS-")) {
            order = orders.findByOrderNumber(id.toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> ApiException.notFound("Order was not found."));
        } else {
            try {
                order = orders.findById(UUID.fromString(id))
                        .orElseThrow(() -> ApiException.notFound("Order was not found."));
            } catch (IllegalArgumentException e) {
                throw ApiException.notFound("Order was not found.");
            }
        }
        if (email != null && !normalizeEmail(email).equals(order.getCustomerEmail())) {
            throw ApiException.notFound("Order was not found for this email.");
        }
        return OrderDto.from(order);
    }

    @Transactional(readOnly = true)
    public List<OrderDto> history(String email) {
        return orders.findByCustomerEmailOrderByCreatedAtDesc(normalizeEmail(email)).stream().map(OrderDto::from).toList();
    }

    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) throw ApiException.badRequest("Customer email is required.");
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private String fingerprint(String email, Map<String, Integer> quantities) {
        StringBuilder canonical = new StringBuilder(email);
        quantities.forEach((id, quantity) -> canonical.append('\n').append(id.length()).append(':')
                .append(id).append(':').append(quantity));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
