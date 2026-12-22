package com.shopstream.store.catalog;

import java.math.BigDecimal;
import java.util.List;

public record ProductDto(String id, String sku, String name, String shortDescription, String description,
                         Category category, BigDecimal price, int stockLevel, List<String> tags,
                         ProductStatus status, String imageUrl) {
    public static ProductDto from(Product product) {
        return new ProductDto(product.getId(), product.getSku(), product.getName(), product.getShortDescription(),
                product.getDescription(), product.getCategory(), product.getPrice(), product.getStockLevel(),
                product.tagList(), product.getStatus(), product.getImageUrl());
    }
}
