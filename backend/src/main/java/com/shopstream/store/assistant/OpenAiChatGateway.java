package com.shopstream.store.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.shopstream.store.common.JsonHttpClient;
import com.shopstream.store.common.ProviderException;
import com.shopstream.store.config.StoreProperties;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiChatGateway implements ChatGateway {
    private final JsonHttpClient http;
    private final StoreProperties.Provider provider;

    public OpenAiChatGateway(JsonHttpClient http, StoreProperties properties) {
        this.http = http;
        provider = properties.chat();
    }

    @Override
    public boolean configured() { return provider.configured(); }

    @Override
    public JsonNode complete(List<JsonNode> messages, JsonNode tools) {
        if (!configured()) throw new ProviderException("Chat provider is not configured.");
        Map<String, String> headers = provider.apiKey() == null || provider.apiKey().isBlank()
                ? Map.of() : Map.of("Authorization", "Bearer " + provider.apiKey());
        JsonHttpClient.Result response = http.request("POST", provider.endpoint("/chat/completions"),
                Map.of("model", provider.model(), "messages", messages, "tools", tools, "temperature", 0,
                        "max_tokens", 500, "stream", false), headers, Duration.ofSeconds(90));
        if (!response.successful()) throw new ProviderException("Chat provider returned HTTP " + response.status());
        JsonNode message = response.body().path("choices").path(0).path("message");
        if (!message.isObject()) throw new ProviderException("The chat provider returned an invalid response.");
        return message;
    }
}
