package com.shopstream.store.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Component
public class JsonHttpClient {
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public JsonHttpClient(ObjectMapper mapper) { this.mapper = mapper; }

    public record Result(int status, JsonNode body) {
        public boolean successful() { return status >= 200 && status < 300; }
    }

    public Result request(String method, URI uri, Object body, Map<String, String> headers, Duration timeout) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                    .timeout(timeout).header("Accept", "application/json");
            headers.forEach(request::header);
            if (body != null) {
                request.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            } else {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json;
            try {
                json = mapper.readTree(response.body());
            } catch (IOException e) {
                throw new ProviderException("The service returned an unreadable response.");
            }
            if (json == null) throw new ProviderException("The service returned an empty response.");
            return new Result(response.statusCode(), json);
        } catch (IOException e) {
            throw new ProviderException("Could not communicate with the service.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException("Request interrupted.", e);
        }
    }
}
