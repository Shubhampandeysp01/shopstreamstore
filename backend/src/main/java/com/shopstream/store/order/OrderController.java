package com.shopstream.store.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/orders")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<OrderDto> place(@Valid @RequestBody PlaceOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        OrderTransaction.Placement placement = service.place(request, key);
        if (placement.replayed()) return ResponseEntity.ok(placement.order());
        return ResponseEntity.created(URI.create("/orders/" + placement.order().id())).body(placement.order());
    }

    @GetMapping("/{id}")
    public OrderDto detail(@PathVariable String id, @RequestParam(required = false) @Email String customerEmail) {
        return service.detail(id, customerEmail);
    }

    @GetMapping
    public List<OrderDto> list(@RequestParam @NotBlank @Email String customerEmail) {
        return service.history(customerEmail);
    }
}
