package com.shopstream.store.search;

import com.shopstream.store.catalog.*;
import com.shopstream.store.common.ApiException;
import com.shopstream.store.common.ProviderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class SearchService {
    private static final Logger log = LoggerFactory.getLogger(SearchService.class);
    private static final double VECTOR_WEIGHT = 0.85;
    private final CatalogService catalog;
    private final EmbeddingGateway gateway;
    private final ProductEmbeddingIndex index;

    public record Result(String productId, String name, BigDecimal price, int stockLevel, ProductStatus status,
                         int rank, double score, ProductDto product) {}
    public record Response(String query, String searchMode, List<Result> results) {}
    private record Scored(Product product, double score) {}

    public SearchService(CatalogService catalog, EmbeddingGateway gateway, ProductEmbeddingIndex index) {
        this.catalog = catalog;
        this.gateway = gateway;
        this.index = index;
    }

    public Response search(String query, int limit, Category category) {
        if (query == null || query.isBlank() || query.length() > 500) throw ApiException.badRequest("Query must contain 1–500 characters.");
        if (limit < 1 || limit > 50) throw ApiException.badRequest("Limit must be between 1 and 50.");
        List<Product> products = catalog.products(category);
        Set<String> terms = LexicalMatcher.tokens(query);
        ProductEmbeddingIndex.Snapshot snapshot = index.snapshot();
        if (gateway.configured() && snapshot.ready() && gateway.model().equals(snapshot.model())
                && products.stream().allMatch(product -> snapshot.vectors().containsKey(product.getId()))) {
            try {
                float[] queryVector = Vectors.normalized(gateway.embedQuery(query));
                if (queryVector.length != snapshot.dimensions()) {
                    index.invalidate(snapshot);
                    throw new ProviderException("Embedding model dimension changed.");
                }
                List<Scored> ranked = products.stream().map(product -> {
                    double vectorScore = (Vectors.cosine(queryVector, snapshot.vectors().get(product.getId())) + 1) / 2;
                    double lexical = LexicalMatcher.score(terms, product);
                    return new Scored(product, VECTOR_WEIGHT * vectorScore + (1 - VECTOR_WEIGHT) * lexical);
                }).toList();
                return response(query, "HYBRID", ranked, limit);
            } catch (RuntimeException e) {
                log.warn("Semantic search degraded: {}", e.getMessage());
            }
        }
        List<Scored> keyword = products.stream().map(product -> new Scored(product, LexicalMatcher.score(terms, product)))
                .filter(candidate -> candidate.score() > 0).toList();
        return response(query, "KEYWORD_FALLBACK", keyword, limit);
    }

    private Response response(String query, String mode, List<Scored> scored, int limit) {
        List<Scored> sorted = scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparing(value -> value.product().getId()))
                .limit(limit).toList();
        List<Result> results = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Scored candidate = sorted.get(i);
            Product product = candidate.product();
            results.add(new Result(product.getId(), product.getName(), product.getPrice(), product.getStockLevel(),
                    product.getStatus(), i + 1, Math.round(candidate.score() * 10000.0) / 10000.0, ProductDto.from(product)));
        }
        return new Response(query, mode, results);
    }
}
