package com.dsp.orderservice.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dsp.orderservice.messaging.command.CommandEnvelope;
import com.dsp.orderservice.messaging.command.CommandOutbox;
import com.dsp.orderservice.messaging.command.ReserveStock;
import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.saga.application.SagaRepository;
import com.dsp.orderservice.saga.domain.OrderSaga;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

class OrderServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final SagaRepository sagas = mock(SagaRepository.class);
    private final CommandOutbox outbox = mock(CommandOutbox.class);
    private final OrderService service = new OrderService(
            orders, sagas, outbox, Clock.systemUTC(), mock(PlatformTransactionManager.class));

    private final CreateOrderCommand command = new CreateOrderCommand("key", UUID.randomUUID(), UUID.randomUUID(), "EUR",
            List.of(new CreateOrderCommand.Line(UUID.randomUUID(), 2, BigDecimal.TEN)));

    @Test
    void startsSagaAndQueuesReserveStockCorrelatedWithIt() {
        Order order = service.create(command);

        var saga = ArgumentCaptor.forClass(OrderSaga.class);
        verify(sagas).add(saga.capture());
        var envelope = ArgumentCaptor.<CommandEnvelope<?>>captor();
        verify(outbox).append(any(), any(), any(), envelope.capture());
        assertThat(envelope.getValue().correlationId()).isEqualTo(saga.getValue().id());
        assertThat(envelope.getValue().causationId()).isNull();
        assertThat(((ReserveStock) envelope.getValue().payload()).orderId()).isEqualTo(order.id());
    }

    @Test
    void repeatedKeyReturnsTheOriginalOrderAndRejectsDifferentContent() {
        var hash = ArgumentCaptor.forClass(String.class);
        Order first = service.create(command);
        verify(orders).add(any(), anyString(), hash.capture());
        when(orders.findByIdempotencyKey("key"))
                .thenReturn(Optional.of(new OrderRepository.StoredRequest(first.id(), hash.getValue())));
        when(orders.findById(first.id())).thenReturn(Optional.of(first));
        org.mockito.Mockito.clearInvocations(orders, outbox);

        assertThat(service.create(command)).isSameAs(first);
        var other = new CreateOrderCommand("key", command.customerId(), command.sellerId(), "USD", command.items());
        assertThatThrownBy(() -> service.create(other)).isInstanceOf(IdempotencyKeyReusedException.class);
        verify(orders, never()).add(any(), any(), any());
        verify(outbox, never()).append(any(), any(), any(), any());
    }
}
