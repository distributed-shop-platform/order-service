package com.dsp.orderservice.order.api;

import com.dsp.orderservice.order.application.CreateOrderCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

record CreateOrderRequest(
        @NotNull UUID customerId,
        @NotNull UUID sellerId,
        @NotBlank String currency,
        @NotEmpty List<@NotNull @Valid Item> items) {

    record Item(
            @NotNull UUID productId,
            @NotNull @Positive Integer quantity,
            @NotNull @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal unitPrice) {
    }

    CreateOrderCommand toCommand(String idempotencyKey) {
        return new CreateOrderCommand(idempotencyKey, customerId, sellerId, currency, items.stream()
                .map(item -> new CreateOrderCommand.Line(item.productId(), item.quantity(), item.unitPrice()))
                .toList());
    }
}
