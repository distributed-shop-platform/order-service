package com.dsp.orderservice.order.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateOrderCommand(String idempotencyKey, UUID customerId, UUID sellerId, String currency,
                                 List<Line> items) {

    public record Line(UUID productId, int quantity, BigDecimal unitPrice) {
    }
}
