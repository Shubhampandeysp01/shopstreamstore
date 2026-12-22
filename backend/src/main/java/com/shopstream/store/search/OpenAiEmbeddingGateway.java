package com.shopstream.store.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.shopstream.store.common.JsonHttpClient;
import com.shopstream.store.common.ProviderException;
import com.shopstream.store.config.StoreProperties;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiEmbeddingGateway implements EmbeddingGateway {
    private final JsonHttpClient http;
    private final StoreProperties.Provider provider;

    public OpenAiEmbeddingGateway(JsonHttpClient http, StoreProperties properties) {
        this.http = http;
        provider = properties.embeddings();
    }

    public boolean configured() { return provider.configured(); }
    public String model() { return provider.model(); }

    @Override
    public List<float[]> embedDocuments(List<String> documents) {
        if (model().startsWith("nomic-embed-text")) {
            return embed(documents.stream().map(text -> "search_document: " + text).toList());
        }
        return embed(documents);
    }

    @Override
    public float[] embedQuery(String query) {
        String input = model().startsWith("nomic-embed-text") ? "search_query: " + query : query;
        return embed(List.of(input)).get(0);
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (!configured()) throw new ProviderException("Embedding provider is not configured.");
        if (texts.isEmpty()) return List.of();

        Map<String, String> headers = provider.apiKey() == null || provider.apiKey().isBlank() ?
                Map.of() : Map.of("Authorization", "Bearer " + provider.apiKey());
        JsonHttpClient.Result response = http.request("POST", provider.endpoint("/embeddings"),
                Map.of("model", model(), "input", texts), headers, Duration.ofSeconds(45));
        if (!response.successful()) throw new ProviderException("Embedding provider returned HTTP " + response.status());

        JsonNode data = response.body().path("data");
        if (!data.isArray() || data.size() != texts.size()) throw new ProviderException("Incomplete embedding response.");
        float[][] vectors = new float[texts.size()][];
        for (JsonNode item : data) {
            int index = item.path("index").asInt(-1);
            JsonNode embedding = item.path("embedding");
            if (index < 0 || index >= vectors.length || vectors[index] != null || !embedding.isArray()) {
                throw new ProviderException("Invalid embedding response.");
            }
            float[] vector = new float[embedding.size()];
            for (int i = 0; i < vector.length; i++) {
                if (!embedding.get(i).isNumber()) throw new ProviderException("Invalid embedding value.");
                vector[i] = embedding.get(i).floatValue();
            }
            vectors[index] = vector;
        }
        if (Arrays.stream(vectors).anyMatch(vector -> vector == null)) throw new ProviderException("Missing embedding.");
        return new ArrayList<>(Arrays.asList(vectors));
    }
}
