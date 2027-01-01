package com.dsp.orderservice.saga.application;

import com.dsp.orderservice.saga.domain.OrderSaga;
import java.util.Optional;
import java.util.UUID;

public interface SagaRepository {

    void add(OrderSaga saga);

    Optional<OrderSaga> findById(UUID id);

    void update(OrderSaga saga);
}
