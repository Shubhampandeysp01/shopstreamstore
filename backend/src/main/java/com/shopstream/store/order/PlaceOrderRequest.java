package com.shopstream.store.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record PlaceOrderRequest(
        @NotBlank @Email @Size(max = 254) String customerEmail,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid Line> lines) {
    public record Line(@NotBlank String productId, @NotNull @Min(1) @Max(1000) Integer quantity) {}
}
