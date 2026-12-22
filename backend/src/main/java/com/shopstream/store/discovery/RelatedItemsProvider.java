package com.shopstream.store.discovery;

import com.shopstream.store.catalog.ProductDto;
import java.math.BigDecimal;
import java.util.List;

public interface RelatedItemsProvider {
    record Item(String productId, String name, BigDecimal price, String reason, ProductDto product) {}
    List<Item> related(String productId, RelationType type);
}
