package com.dsp.orderservice.saga.infrastructure;

import com.dsp.orderservice.saga.application.SagaRepository;
import com.dsp.orderservice.saga.domain.OrderSaga;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaSagaRepository implements SagaRepository {

    private final EntityManager entityManager;

    JpaSagaRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(OrderSaga saga) {
        entityManager.persist(OrderSagaEntity.from(saga));
    }

    @Override
    public Optional<OrderSaga> findById(UUID id) {
        return Optional.ofNullable(entityManager.find(OrderSagaEntity.class, id)).map(OrderSagaEntity::toDomain);
    }

    @Override
    public void update(OrderSaga saga) {
        find(saga.id()).apply(saga);
    }

    private OrderSagaEntity find(UUID id) {
        return Optional.ofNullable(entityManager.find(OrderSagaEntity.class, id))
                .orElseThrow(() -> new IllegalStateException("Saga " + id + " not found"));
    }
}
