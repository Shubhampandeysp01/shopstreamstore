package com.shopstream.store.order;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<CustomerOrder, UUID> {
    @EntityGraph(attributePaths = "lines")
    Optional<CustomerOrder> findByOrderNumber(String orderNumber);

    @EntityGraph(attributePaths = "lines")
    Optional<CustomerOrder> findByIdempotencyKey(String key);

    @EntityGraph(attributePaths = "lines")
    List<CustomerOrder> findByCustomerEmailOrderByCreatedAtDesc(String customerEmail);
}
