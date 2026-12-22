package com.shopstream.store.order;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "customer_orders")
public class CustomerOrder {
    @Id
    private UUID id;
    @Column(nullable = false, unique = true)
    private String orderNumber;
    @Column(nullable = false)
    private String customerEmail;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(unique = true, length = 128)
    private String idempotencyKey;
    @Column(length = 64)
    private String requestFingerprint;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("productId ASC")
    private List<OrderLine> lines = new ArrayList<>();

    protected CustomerOrder() {}

    public CustomerOrder(String email, String key, String fingerprint) {
        id = UUID.randomUUID();
        orderNumber = "SS-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        customerEmail = email;
        createdAt = Instant.now();
        status = OrderStatus.PLACED;
        idempotencyKey = key;
        requestFingerprint = fingerprint;
    }

    void addLine(OrderLine line) {
        lines.add(line);
        subtotal = subtotal.add(line.lineTotal());
    }

    public UUID getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public String getCustomerEmail() { return customerEmail; }
    public BigDecimal getSubtotal() { return subtotal; }
    public OrderStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public List<OrderLine> getLines() { return lines; }
}
