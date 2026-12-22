package com.shopstream.store.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.shopstream.store.common.ApiException;
import com.shopstream.store.common.JsonHttpClient;
import com.shopstream.store.config.StoreProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

@Component
public class StorefrontApiClient {
    private final JsonHttpClient http;
    private final String baseUrl;

    public StorefrontApiClient(JsonHttpClient http, StoreProperties properties) {
        this.http = http;
        this.baseUrl = properties.internalApi().replaceAll("/+$", "");
    }

    public JsonNode search(String query) {
        return request("POST", "/search/semantic", Map.of("query", query, "limit", 5), Map.of());
    }

    public JsonNode product(String id) {
        return request("GET", "/products/" + escape(id), null, Map.of());
    }

    public JsonNode related(String id, String type) {
        return request("GET", "/products/" + escape(id) + "/related?type=" + escape(type), null, Map.of());
    }

    public JsonNode placeOrder(Object body, String key) {
        return request("POST", "/orders", body, Map.of("Idempotency-Key", key));
    }

    private JsonNode request(String method, String path, Object body, Map<String, String> headers) {
        JsonHttpClient.Result result = http.request(method, URI.create(baseUrl + path), body, headers, Duration.ofSeconds(65));
        if (!result.successful()) {
            HttpStatus status = HttpStatus.resolve(result.status());
            throw new ApiException(status == null ? HttpStatus.BAD_GATEWAY : status,
                    result.body().path("code").asText("STOREFRONT_ERROR"),
                    result.body().path("message").asText("The storefront request could not be completed."));
        }
        return result.body();
    }

    private static String escape(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
