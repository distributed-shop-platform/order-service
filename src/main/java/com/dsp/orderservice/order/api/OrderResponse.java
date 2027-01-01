package com.dsp.orderservice.order.api;

import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record OrderResponse(
        UUID orderId,
        UUID customerId,
        UUID sellerId,
        String currency,
        OrderStatus status,
        List<Item> items,
        BigDecimal total,
        Instant createdAt) {

    record Item(UUID productId, int quantity, BigDecimal unitPrice) {
    }

    static OrderResponse from(Order order) {
        return new OrderResponse(order.id(), order.customerId(), order.sellerId(), order.currency(), order.status(),
                order.items().stream()
                        .map(item -> new Item(item.productId(), item.quantity(), item.unitPrice()))
                        .toList(),
                order.total(), order.createdAt());
    }
}
