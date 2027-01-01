package com.dsp.orderservice.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

public final class Order {

    private final UUID id;
    private final UUID customerId;
    private final UUID sellerId;
    private final String currency;
    private final List<OrderItem> items;
    private final Instant createdAt;
    private OrderStatus status;

    private Order(UUID id, UUID customerId, UUID sellerId, String currency, List<OrderItem> items,
                  OrderStatus status, Instant createdAt) {
        this.id = id;
        this.customerId = customerId;
        this.sellerId = sellerId;
        this.currency = currency;
        this.items = items;
        this.status = status;
        this.createdAt = createdAt;
    }

    public static Order create(UUID id, UUID customerId, UUID sellerId, String currency,
                               List<OrderItem> items, Instant createdAt) {
        if (customerId == null) {
            throw new InvalidOrderException("customerId is required");
        }
        if (sellerId == null) {
            throw new InvalidOrderException("sellerId is required");
        }
        if (items == null || items.isEmpty()) {
            throw new InvalidOrderException("at least one item is required");
        }
        requireIsoCurrency(currency);
        return new Order(id, customerId, sellerId, currency, List.copyOf(items), OrderStatus.PENDING, createdAt);
    }

    public static Order restore(UUID id, UUID customerId, UUID sellerId, String currency, List<OrderItem> items,
                                OrderStatus status, Instant createdAt) {
        return new Order(id, customerId, sellerId, currency, List.copyOf(items), status, createdAt);
    }

    private static void requireIsoCurrency(String currency) {
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidOrderException("currency must be an ISO 4217 code");
        }
    }

    /** PENDING → PROCESSING: la Saga de reserva de stock ha empezado. */
    public void startProcessing() {
        transitionTo(OrderStatus.PENDING, OrderStatus.PROCESSING);
    }

    /** PROCESSING → CONFIRMED: todas las operaciones críticas han terminado con éxito. */
    public void confirm() {
        transitionTo(OrderStatus.PROCESSING, OrderStatus.CONFIRMED);
    }

    /** PROCESSING → CANCELLED: una operación crítica ha fallado. */
    public void cancel() {
        transitionTo(OrderStatus.PROCESSING, OrderStatus.CANCELLED);
    }

    private void transitionTo(OrderStatus expected, OrderStatus target) {
        if (status != expected) {
            throw new IllegalStateException("Order " + id + " cannot go from " + status + " to " + target);
        }
        status = target;
    }

    public BigDecimal total() {
        return items.stream().map(OrderItem::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public UUID id() {
        return id;
    }

    public UUID customerId() {
        return customerId;
    }

    public UUID sellerId() {
        return sellerId;
    }

    public String currency() {
        return currency;
    }

    public List<OrderItem> items() {
        return items;
    }

    public OrderStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
