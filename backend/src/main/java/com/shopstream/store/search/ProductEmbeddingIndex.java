package com.shopstream.store.search;

import com.shopstream.store.catalog.CatalogService;
import com.shopstream.store.catalog.Product;
import com.shopstream.store.common.ProviderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProductEmbeddingIndex {
    private static final Logger log = LoggerFactory.getLogger(ProductEmbeddingIndex.class);
    private static final int BATCH_SIZE = 16;
    private final CatalogService catalog;
    private final EmbeddingGateway gateway;
    private volatile boolean applicationReady;
    private volatile Snapshot snapshot = new Snapshot("", 0, Map.of());

    public record Snapshot(String model, int dimensions, Map<String, float[]> vectors) {
        public boolean ready() { return dimensions > 0 && !vectors.isEmpty(); }
    }

    public ProductEmbeddingIndex(CatalogService catalog, EmbeddingGateway gateway) {
        this.catalog = catalog;
        this.gateway = gateway;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ready() { applicationReady = true; }

    @Scheduled(initialDelay = 1000, fixedDelay = 15000)
    public void refreshWhenNeeded() {
        if (applicationReady && gateway.configured() && !snapshot.ready()) {
            try {
                rebuild();
            } catch (RuntimeException exception) {
                log.warn("Embedding index unavailable; keyword fallback is active: {}", exception.getMessage());
            }
        }
    }

    public synchronized void rebuild() {
        List<Product> products = catalog.products(null);
        if (products.isEmpty()) return;
        Map<String, float[]> next = new HashMap<>();
        int dimensions = 0;
        for (int start = 0; start < products.size(); start += BATCH_SIZE) {
            List<Product> batch = products.subList(start, Math.min(start + BATCH_SIZE, products.size()));
            List<float[]> vectors = gateway.embedDocuments(batch.stream().map(Product::embeddingText).toList());
            if (vectors.size() != batch.size()) throw new ProviderException("Incomplete product index.");
            for (int i = 0; i < batch.size(); i++) {
                float[] vector = Vectors.normalized(vectors.get(i));
                if (dimensions == 0) dimensions = vector.length;
                if (vector.length != dimensions) throw new ProviderException("Inconsistent embedding dimensions.");
                next.put(batch.get(i).getId(), vector);
            }
        }
        snapshot = new Snapshot(gateway.model(), dimensions, Map.copyOf(next));
        log.info("Indexed {} products with {} ({} dimensions).", next.size(), gateway.model(), dimensions);
    }

    public Snapshot snapshot() { return snapshot; }

    public synchronized void invalidate(Snapshot observed) {
        if (snapshot == observed) snapshot = new Snapshot("", 0, Map.of());
    }
}
