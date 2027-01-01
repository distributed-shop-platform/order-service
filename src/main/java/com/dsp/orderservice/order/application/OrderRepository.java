package com.dsp.orderservice.order.application;

import com.dsp.orderservice.order.domain.Order;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

    void add(Order order, String idempotencyKey, String requestHash);

    void update(Order order);

    Optional<Order> findById(UUID id);

    Optional<StoredRequest> findByIdempotencyKey(String idempotencyKey);

    record StoredRequest(UUID orderId, String requestHash) {
    }
}
