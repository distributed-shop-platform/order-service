package com.dsp.orderservice.order.infrastructure.persistence;

import com.dsp.orderservice.order.application.OrderNotFoundException;
import com.dsp.orderservice.order.application.OrderRepository;
import com.dsp.orderservice.order.domain.Order;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaOrderRepository implements OrderRepository {

    private final EntityManager entityManager;

    JpaOrderRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(Order order, String idempotencyKey, String requestHash) {
        entityManager.persist(OrderEntity.from(order, idempotencyKey, requestHash));
        entityManager.flush();
    }

    @Override
    public void update(Order order) {
        Optional.ofNullable(entityManager.find(OrderEntity.class, order.id()))
                .orElseThrow(() -> new OrderNotFoundException(order.id()))
                .applyStatus(order.status());
    }

    @Override
    public Optional<Order> findById(UUID id) {
        return Optional.ofNullable(entityManager.find(OrderEntity.class, id)).map(OrderEntity::toDomain);
    }

    @Override
    public Optional<StoredRequest> findByIdempotencyKey(String idempotencyKey) {
        return entityManager
                .createQuery("select o from OrderEntity o where o.idempotencyKey = :key", OrderEntity.class)
                .setParameter("key", idempotencyKey)
                .getResultStream()
                .findFirst()
                .map(entity -> new StoredRequest(entity.id(), entity.requestHash()));
    }
}
