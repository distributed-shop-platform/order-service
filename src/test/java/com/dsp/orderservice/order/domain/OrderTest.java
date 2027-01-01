package com.dsp.orderservice.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static final OrderItem ITEM = new OrderItem(UUID.randomUUID(), 3, new BigDecimal("10.5"));

    private static Order order(String currency, List<OrderItem> items) {
        return Order.create(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), currency, items, Instant.now());
    }

    @Test
    void startsPendingAndComputesTotal() {
        Order order = order("EUR", List.of(ITEM, ITEM));

        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.total()).isEqualByComparingTo("63.00");
    }

    @Test
    void cannotConfirmOrCancelBeforeProcessing() {
        Order order = order("EUR", List.of(ITEM));

        assertThatThrownBy(order::confirm).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(order::cancel).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsInvalidData() {
        assertThatThrownBy(() -> order("EUR", List.of())).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> order("XXXX", List.of(ITEM))).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> Order.create(UUID.randomUUID(), UUID.randomUUID(), null, "EUR", List.of(ITEM),
                Instant.now())).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> new OrderItem(UUID.randomUUID(), 0, BigDecimal.ONE))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> new OrderItem(UUID.randomUUID(), 1, new BigDecimal("1.001")))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> new OrderItem(UUID.randomUUID(), 1, new BigDecimal("-1")))
                .isInstanceOf(InvalidOrderException.class);
    }

    @Test
    void finalStatusCannotChange() {
        Order order = order("EUR", List.of(ITEM));
        order.startProcessing();
        order.confirm();

        assertThatThrownBy(order::cancel).isInstanceOf(IllegalStateException.class);
    }
}
