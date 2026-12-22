package com.shopstream.store.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderDto(UUID id, String orderNumber, String customerEmail, BigDecimal subtotal,
                       OrderStatus status, Instant createdAt, List<Line> lines) {
    public record Line(String productId, String productName, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {}

    public static OrderDto from(CustomerOrder order) {
        return new OrderDto(order.getId(), order.getOrderNumber(), order.getCustomerEmail(), order.getSubtotal(),
                order.getStatus(), order.getCreatedAt(), order.getLines().stream()
                        .map(line -> new Line(line.getProductId(), line.getProductName(), line.getQuantity(),
                                line.getUnitPrice(), line.lineTotal())).toList());
    }
}
