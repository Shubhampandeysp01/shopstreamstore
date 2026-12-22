package com.shopstream.store.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;

@ConfigurationProperties("shopstream")
public record StoreProperties(String frontendOrigin, String internalApi, Provider embeddings, Provider chat) {
    public record Provider(String baseUrl, String apiKey, String model) {
        public boolean configured() {
            if (baseUrl == null || model == null || model.isBlank()) return false;
            try {
                URI uri = URI.create(baseUrl);
                String host = uri.getHost();
                if (host == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return false;
                return (apiKey != null && !apiKey.isBlank())
                        || "localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        public URI endpoint(String path) {
            return URI.create(baseUrl.replaceAll("/+$", "") + path);
        }
    }
}
