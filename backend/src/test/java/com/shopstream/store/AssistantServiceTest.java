package com.shopstream.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopstream.store.assistant.AssistantService;
import com.shopstream.store.assistant.ChatGateway;
import com.shopstream.store.assistant.StorefrontApiClient;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AssistantServiceTest {
    private ValidatorFactory factory;
    private AssistantService service;
    private ChatGateway gateway;
    private StorefrontApiClient store;
    private ObjectMapper mapper;

    @BeforeEach
    void init() throws Exception {
        mapper = new ObjectMapper().findAndRegisterModules();
        factory = Validation.buildDefaultValidatorFactory();
        gateway = mock(ChatGateway.class);
        store = mock(StorefrontApiClient.class);
        service = new AssistantService(gateway, store, mapper, factory.getValidator());
        when(gateway.configured()).thenReturn(true);
        when(store.product("PRD-001")).thenReturn(json("""
                {"id":"PRD-001","name":"Wireless Earbuds Pro","price":79.99,"stockLevel":45,"status":"ACTIVE"}
                """));
        when(gateway.complete(anyList(), any())).thenReturn(json("""
                {"role":"assistant","tool_calls":[{"id":"preview-1","function":{"name":"prepareOrder",
                "arguments":{"customerEmail":"demo@example.com","lines":[{"productId":"PRD-001","quantity":1}]}}}]}
                """));
        when(store.placeOrder(any(), anyString())).thenReturn(json("""
                {"id":"d53b6cfb-a3fc-4544-a7aa-da13a3d1b64f","orderNumber":"SS-DEMO","customerEmail":"demo@example.com",
                "subtotal":79.99,"status":"PLACED","createdAt":"2026-01-01T00:00:00Z",
                "lines":[{"productId":"PRD-001","productName":"Wireless Earbuds Pro","quantity":1,"unitPrice":79.99,"lineTotal":79.99}]}
                """));
    }

    @AfterEach
    void close() { factory.close(); }

    @Test
    void requiresConfirmationAndDoesNotPlaceTwice() {
        var preview = service.chat("abc", "Order the earbuds for demo@example.com", null, null);
        assertThat(preview.pendingOrder()).isNotNull();
        verify(store, never()).placeOrder(any(), anyString());
        var stale = service.chat("abc", "Confirm", "bad-token", "CONFIRM");
        assertThat(stale.order()).isNull();
        verify(store, never()).placeOrder(any(), anyString());
        var first = service.chat("abc", "Yes, place it", preview.pendingOrder().confirmationToken(), "CONFIRM");
        assertThat(first.order().orderNumber()).isEqualTo("SS-DEMO");
        var repeated = service.chat("abc", "Yes, place it", preview.pendingOrder().confirmationToken(), "CONFIRM");
        assertThat(repeated.order().orderNumber()).isEqualTo("SS-DEMO");
        verify(store, times(1)).placeOrder(any(), anyString());
    }

    @Test
    void cancellationInvalidatesPreview() {
        var preview = service.chat("abc", "Order the earbuds", null, null);
        service.chat("abc", "Cancel order", null, "CANCEL");
        var confirmation = service.chat("abc", "Confirm", preview.pendingOrder().confirmationToken(), "CONFIRM");
        assertThat(confirmation.order()).isNull();
        verify(store, never()).placeOrder(any(), anyString());
    }

    @Test
    void wrappedLocalModelArgumentsAreGroundedBySearchTool() throws Exception {
        when(gateway.complete(anyList(), any()))
                .thenReturn(json("""
                        {"role":"assistant","tool_calls":[{"id":"search-1","function":{"name":"searchProducts",
                        "arguments":{"query":{"type":"string","value":"commuting audio"}}}}]}
                        """))
                .thenReturn(json("""
                        {"role":"assistant","content":"Here are your matches."}
                        """));
        when(store.search("commuting audio")).thenReturn(json("""
                {"searchMode":"HYBRID","results":[{"product":{"id":"PRD-001","name":"Wireless Earbuds Pro",
                "price":79.99,"stockLevel":45,"status":"ACTIVE"}}]}
                """));
        var response = service.chat("search", "Find earbuds", null, null);
        assertThat(response.suggestedProducts()).hasSize(1);
        assertThat(response.suggestedProducts().get(0).id()).isEqualTo("PRD-001");
        verify(store).search("commuting audio");
        verify(store, never()).placeOrder(any(), anyString());
    }

    private JsonNode json(String text) throws Exception { return mapper.readTree(text); }
}
