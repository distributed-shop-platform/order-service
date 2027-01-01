package com.dsp.orderservice.order.infrastructure.persistence;

import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.order.domain.OrderItem;
import com.dsp.orderservice.order.domain.OrderStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "seller_id")
    private UUID sellerId;

    private String currency;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Column(name = "request_hash")
    private String requestHash;

    @Version
    private Long version;

    @ElementCollection
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderItemEmbeddable> items = new ArrayList<>();

    protected OrderEntity() {
    }

    static OrderEntity from(Order order, String idempotencyKey, String requestHash) {
        OrderEntity entity = new OrderEntity();
        entity.id = order.id();
        entity.customerId = order.customerId();
        entity.sellerId = order.sellerId();
        entity.currency = order.currency();
        entity.status = order.status();
        entity.createdAt = order.createdAt();
        entity.idempotencyKey = idempotencyKey;
        entity.requestHash = requestHash;
        order.items().forEach(item -> entity.items.add(
                new OrderItemEmbeddable(item.productId(), item.quantity(), item.unitPrice())));
        return entity;
    }

    Order toDomain() {
        return Order.restore(id, customerId, sellerId, currency, items.stream()
                .map(item -> new OrderItem(item.productId(), item.quantity(), item.unitPrice()))
                .toList(), status, createdAt);
    }

    void applyStatus(OrderStatus newStatus) {
        status = newStatus;
    }

    UUID id() {
        return id;
    }

    String requestHash() {
        return requestHash;
    }
}
