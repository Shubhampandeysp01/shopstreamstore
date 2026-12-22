package com.shopstream.store.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "products")
public class Product {
    @Id
    private String id;
    @Column(nullable = false, unique = true)
    private String sku;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String shortDescription;
    @Column(nullable = false, length = 2000)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;
    @Column(nullable = false)
    private int stockLevel;
    @Column(nullable = false, length = 500)
    private String tags;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductStatus status;
    private String imageUrl;

    protected Product() {}

    public Product(String id, String sku, String name, String shortDescription, String description,
                   Category category, BigDecimal price, int stockLevel, String tags, String imageUrl) {
        this.id = id;
        this.sku = sku;
        this.name = name;
        this.shortDescription = shortDescription;
        this.description = description;
        this.category = category;
        this.price = price;
        this.stockLevel = stockLevel;
        this.tags = tags;
        this.status = stockLevel == 0 ? ProductStatus.OUT_OF_STOCK : ProductStatus.ACTIVE;
        this.imageUrl = imageUrl;
    }

    public void decrementStock(int quantity) {
        if (quantity <= 0 || quantity > stockLevel) throw new IllegalArgumentException("Invalid stock decrement");
        stockLevel -= quantity;
        if (stockLevel == 0) status = ProductStatus.OUT_OF_STOCK;
    }

    public String getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getShortDescription() { return shortDescription; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public BigDecimal getPrice() { return price; }
    public int getStockLevel() { return stockLevel; }
    public String getTags() { return tags; }
    public ProductStatus getStatus() { return status; }
    public String getImageUrl() { return imageUrl; }

    public List<String> tagList() {
        return Arrays.stream(tags.split(",")).map(String::trim).filter(tag -> !tag.isBlank()).toList();
    }

    public String embeddingText() {
        return String.join(". ", name, shortDescription, description, category.name(), tags);
    }
}
