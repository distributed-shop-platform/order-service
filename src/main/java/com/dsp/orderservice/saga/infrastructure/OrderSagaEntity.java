package com.dsp.orderservice.saga.infrastructure;

import com.dsp.orderservice.saga.domain.OrderSaga;
import com.dsp.orderservice.saga.domain.SagaStatus;
import com.dsp.orderservice.saga.domain.SagaStep;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "order_saga")
class OrderSagaEntity {

    @Id
    private UUID id;

    @Column(name = "order_id")
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    private SagaStatus status;

    @Enumerated(EnumType.STRING)
    private SagaStep step;

    @Version
    private Long version;

    protected OrderSagaEntity() {
    }

    static OrderSagaEntity from(OrderSaga saga) {
        OrderSagaEntity entity = new OrderSagaEntity();
        entity.id = saga.id();
        entity.orderId = saga.orderId();
        entity.status = saga.status();
        entity.step = saga.step();
        return entity;
    }

    OrderSaga toDomain() {
        return OrderSaga.restore(id, orderId, status, step);
    }

    void apply(OrderSaga saga) {
        status = saga.status();
        step = saga.step();
    }
}
