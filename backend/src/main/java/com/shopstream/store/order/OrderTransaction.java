package com.shopstream.store.order;

import com.shopstream.store.catalog.Product;
import com.shopstream.store.catalog.ProductRepository;
import com.shopstream.store.catalog.ProductStatus;
import com.shopstream.store.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class OrderTransaction {
    private final OrderRepository orders;
    private final ProductRepository products;

    public OrderTransaction(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    public record Placement(OrderDto order, boolean replayed) {}

    @Transactional
    public Placement place(String email, Map<String, Integer> quantities, String key, String fingerprint) {
        Placement existing = existing(key, fingerprint);
        if (existing != null) return existing;

        // The caller sorts the IDs, so concurrent orders acquire locks in the same order.
        Map<String, Product> locked = new LinkedHashMap<>();
        for (String productId : quantities.keySet()) {
            Product product = products.lockById(productId)
                    .orElseThrow(() -> ApiException.notFound("Product " + productId + " was not found."));
            locked.put(productId, product);
        }
        existing = existing(key, fingerprint);
        if (existing != null) return existing;

        for (Product product : locked.values()) {
            int quantity = quantities.get(product.getId());
            if (product.getStatus() != ProductStatus.ACTIVE || product.getStockLevel() < quantity) {
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        product.getName() + " has only " + product.getStockLevel() + " units available.",
                        product.getId());
            }
        }

        CustomerOrder order = new CustomerOrder(email, key, fingerprint);
        locked.values().forEach(product -> {
            int quantity = quantities.get(product.getId());
            order.addLine(new OrderLine(order, product, quantity));
            product.decrementStock(quantity);
        });
        return new Placement(OrderDto.from(orders.saveAndFlush(order)), false);
    }

    @Transactional(readOnly = true)
    public Placement replay(String key, String fingerprint) {
        return existing(key, fingerprint);
    }

    private Placement existing(String key, String fingerprint) {
        if (key == null) return null;
        return orders.findByIdempotencyKey(key).map(order -> {
            if (!fingerprint.equals(order.getRequestFingerprint())) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                        "This idempotency key belongs to a different checkout request.");
            }
            return new Placement(OrderDto.from(order), true);
        }).orElse(null);
    }
}
