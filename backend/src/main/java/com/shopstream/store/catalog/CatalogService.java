package com.shopstream.store.catalog;

import com.shopstream.store.common.ApiException;
import org.springframework.stereotype.Service;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class CatalogService {
    private final ProductRepository repository;

    public CatalogService(ProductRepository repository) { this.repository = repository; }

    public record ProductPage(List<ProductDto> content, int page, int size, long totalElements, int totalPages) {}

    public Product get(String id) {
        return repository.findById(id).orElseThrow(() -> ApiException.notFound("Product " + id + " was not found."));
    }

    public List<Product> products(Category category) {
        return repository.findAll().stream()
                .filter(product -> category == null || product.getCategory() == category)
                .sorted(Comparator.comparing(Product::getId)).toList();
    }

    public ProductPage list(int page, int size, Category category, String query) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("Page must be non-negative and size 1–100.");
        String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        List<Product> filtered = products(category).stream()
                .filter(product -> (product.getName() + " " + product.getTags()).toLowerCase(Locale.ROOT).contains(term))
                .toList();
        int start = (int) Math.min((long) page * size, filtered.size());
        int end = Math.min(start + size, filtered.size());
        return new ProductPage(filtered.subList(start, end).stream().map(ProductDto::from).toList(),
                page, size, filtered.size(), (filtered.size() + size - 1) / size);
    }
}
