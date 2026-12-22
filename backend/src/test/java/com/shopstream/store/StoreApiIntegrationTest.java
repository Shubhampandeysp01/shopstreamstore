package com.shopstream.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopstream.store.common.ProviderException;
import com.shopstream.store.search.EmbeddingGateway;
import com.shopstream.store.search.ProductEmbeddingIndex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:store-tests;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop", "shopstream.chat.base-url=https://disabled.example"})
@AutoConfigureMockMvc
class StoreApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired ProductEmbeddingIndex index;
    @MockitoBean EmbeddingGateway gateway;

    @BeforeEach
    void resetInventory() {
        jdbc.update("delete from order_lines");
        jdbc.update("delete from customer_orders");
        jdbc.update("update products set stock_level=45, status='ACTIVE', price=79.99 where id='PRD-001'");
        jdbc.update("update products set stock_level=18, status='ACTIVE' where id='PRD-007'");
    }

    @Test
    void catalogPaginationFiltersAndRelatedRecommendations() throws Exception {
        mvc.perform(get("/products").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(18));
        mvc.perform(get("/products").param("category", "HOME").param("q", "coffee"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].category").value("HOME"));
        mvc.perform(get("/products/unknown")).andExpect(status().isNotFound());
        mvc.perform(get("/products/PRD-001/related").param("type", "COMPLEMENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].productId").value("PRD-007"))
                .andExpect(jsonPath("$[0].reason").isNotEmpty());
        mvc.perform(get("/products/PRD-005/related").param("type", "COMPLEMENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].productId").value("PRD-015"));
        JsonNode similar = json(mvc.perform(get("/products/PRD-001/related").param("type", "SIMILAR"))
                .andExpect(status().isOk()).andReturn());
        similar.forEach(item -> {
            assertThat(item.path("productId").asText()).isNotEqualTo("PRD-001");
            assertThat(item.path("product").path("category").asText()).isEqualTo("ELECTRONICS");
        });

        JsonNode catalog = json(mvc.perform(get("/products").param("size", "100"))
                .andExpect(status().isOk()).andReturn()).path("content");
        for (JsonNode product : catalog) {
            String productId = product.path("id").asText();
            for (String type : List.of("SIMILAR", "COMPLEMENT")) {
                JsonNode recommendations = json(mvc.perform(get("/products/" + productId + "/related").param("type", type))
                        .andExpect(status().isOk()).andReturn());
                assertThat(recommendations.size()).as("%s recommendations for %s", type, productId).isBetween(3, 6);
            }
        }
    }

    @Test
    void searchRanksIndexedItemsAndLabelsFallback() throws Exception {
        when(gateway.configured()).thenReturn(true);
        when(gateway.model()).thenReturn("fixture-model");
        when(gateway.embedDocuments(anyList())).thenAnswer(invocation ->
                ((List<String>) invocation.getArgument(0)).stream().map(text -> {
                    if (text.startsWith("Wireless Earbuds Pro")) return new float[]{1, 0, 0};
                    if (text.startsWith("Running Shorts") || text.startsWith("Hoodie")) return new float[]{0, 1, 0};
                    if (text.startsWith("Ceramic Pour-Over")) return new float[]{0, 0, 1};
                    return new float[]{-1,-1,-1};
                }).toList());
        index.rebuild();
        when(gateway.embedQuery("wireless listening for commuting")).thenReturn(new float[]{1,0,0});
        when(gateway.embedQuery("gift for someone who runs")).thenReturn(new float[]{0,1,0});
        when(gateway.embedQuery("morning coffee ritual")).thenReturn(new float[]{0,0,1});

        search("wireless listening for commuting", "PRD-001");
        search("gift for someone who runs", "PRD-004");
        search("morning coffee ritual", "PRD-005");
        when(gateway.embedQuery("coffee")).thenThrow(new ProviderException("Simulated outage"));
        mvc.perform(post("/search/semantic").contentType("application/json")
                .content("{\"query\":\"coffee\",\"limit\":3}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.searchMode").value("KEYWORD_FALLBACK"))
                .andExpect(jsonPath("$.results[0].productId").isNotEmpty());
        mvc.perform(post("/search/semantic").contentType("application/json").content("{\"query\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void orderStockSnapshotsHistoryAndIdempotency() throws Exception {
        String body = order("shopper@example.com", List.of(Map.of("productId","PRD-001","quantity",1),
                Map.of("productId","PRD-007","quantity",1)));
        MvcResult first = mvc.perform(post("/orders").contentType("application/json").header("Idempotency-Key", "checkout-1").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.subtotal").value(124.98))
                .andExpect(jsonPath("$.lines[0].productName").value("Wireless Earbuds Pro")).andReturn();
        String id = json(first).path("id").asText();
        String publicNumber = json(first).path("orderNumber").asText();
        assertThat(stock("PRD-001")).isEqualTo(44);
        assertThat(stock("PRD-007")).isEqualTo(17);
        mvc.perform(post("/orders").header("Idempotency-Key","checkout-1").contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertThat(stock("PRD-001")).isEqualTo(44);
        mvc.perform(post("/orders").header("Idempotency-Key", "checkout-1").contentType("application/json")
                        .content(order("shopper@example.com", List.of(Map.of("productId","PRD-001","quantity",2)))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        jdbc.update("update products set price=100.00 where id='PRD-001'");
        mvc.perform(get("/orders/" + publicNumber).param("customerEmail","shopper@example.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lines[0].unitPrice").value(79.99));
        mvc.perform(get("/orders").param("customerEmail", "SHOPPER@example.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/orders/" + id).param("customerEmail", "other@example.com")).andExpect(status().isNotFound());
    }

    @Test
    void insufficientStockRollsBackAllLinesAndDuplicateQuantitiesAreCombined() throws Exception {
        String body = order("shopper@example.com", List.of(Map.of("productId","PRD-001","quantity",1),
                Map.of("productId","PRD-007","quantity",19)));
        mvc.perform(post("/orders").contentType("application/json").content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        assertThat(stock("PRD-001")).isEqualTo(45);
        assertThat(stock("PRD-007")).isEqualTo(18);
        assertThat(jdbc.queryForObject("select count(*) from customer_orders", Integer.class)).isZero();
        mvc.perform(post("/orders").contentType("application/json").content(order("shopper@example.com",
                List.of(Map.of("productId","PRD-001","quantity",24),Map.of("productId","PRD-001","quantity",22)))))
                .andExpect(status().isConflict());
        mvc.perform(post("/orders").contentType("application/json").content(order("bad-email", List.of())))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/orders").contentType("application/json").content(order("shopper@example.com",
                List.of(Map.of("productId","PRD-001","quantity",0)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lastUnitCannotBeSoldTwice() throws Exception {
        jdbc.update("update products set stock_level=1 where id='PRD-001'");
        String first = order("one@example.com", List.of(Map.of("productId","PRD-001","quantity",1)));
        String second = order("two@example.com", List.of(Map.of("productId","PRD-001","quantity",1)));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> a = pool.submit(() -> { start.await(); return placeStatus(first, "race-a"); });
            Future<Integer> b = pool.submit(() -> { start.await(); return placeStatus(second, "race-b"); });
            start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(201, 409);
            assertThat(stock("PRD-001")).isZero();
            assertThat(jdbc.queryForObject("select status from products where id='PRD-001'", String.class)).isEqualTo("OUT_OF_STOCK");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentReplayCommitsOneOrder() throws Exception {
        String request = order("one@example.com", List.of(Map.of("productId","PRD-001","quantity",1)));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> a = pool.submit(() -> { start.await(); return placeStatus(request, "shared-key"); });
            Future<Integer> b = pool.submit(() -> { start.await(); return placeStatus(request, "shared-key"); });
            start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(201, 200);
            assertThat(stock("PRD-001")).isEqualTo(44);
            assertThat(jdbc.queryForObject("select count(*) from customer_orders", Integer.class)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void localFrontendOriginCanSubmitSearch() throws Exception {
        mvc.perform(post("/search/semantic").header("Origin", "http://127.0.0.1:5173")
                .contentType("application/json").content("{\"query\":\"coffee\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5173"));
    }

    private int placeStatus(String body, String key) throws Exception {
        return mvc.perform(post("/orders").contentType("application/json").header("Idempotency-Key", key).content(body))
                .andReturn().getResponse().getStatus();
    }

    private void search(String query, String expected) throws Exception {
        JsonNode response = json(mvc.perform(post("/search/semantic").contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("query",query,"limit",3))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.searchMode").value("HYBRID")).andReturn());
        assertThat(response.path("results").toString()).contains(expected);
    }

    private String order(String email, List<Map<String,Object>> lines) throws Exception {
        return mapper.writeValueAsString(Map.of("customerEmail", email, "lines", lines));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private int stock(String id) {
        return jdbc.queryForObject("select stock_level from products where id=?", Integer.class, id);
    }
}
