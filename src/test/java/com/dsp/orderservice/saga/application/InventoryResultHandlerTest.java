package com.dsp.orderservice.saga.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.dsp.orderservice.messaging.event.InboxRepository;
import com.dsp.orderservice.messaging.event.InventoryStockResult;
import com.dsp.orderservice.order.application.OrderRepository;
import com.dsp.orderservice.saga.domain.OrderSaga;
import com.dsp.orderservice.saga.domain.SagaStatus;
import com.dsp.orderservice.saga.domain.SagaStep;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryResultHandlerTest {

    private final InboxRepository inbox = mock(InboxRepository.class);
    private final SagaRepository sagas = mock(SagaRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final InventoryResultHandler handler = new InventoryResultHandler(inbox, sagas, orders, clock);

    @Test
    void rejectsNullResultAsInvalid() {
        assertThatThrownBy(() -> handler.handle(null))
                .isInstanceOf(UnexpectedInventoryResultException.class);

        verifyNoInteractions(inbox, sagas, orders);
    }

    @Test
    void ignoresDuplicateMessages() {
        UUID messageId = UUID.randomUUID();
        when(inbox.markProcessed(eq(messageId), any())).thenReturn(false);

        handler.handle(result(messageId, InventoryStockResult.STOCK_RESERVED, UUID.randomUUID(), UUID.randomUUID()));

        verify(sagas, never()).update(any());
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsResultForSagaThatIsNotAwaitingInventory() {
        UUID sagaId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        OrderSaga finished = OrderSaga.restore(sagaId, orderId, SagaStatus.COMPLETED, SagaStep.DONE);
        when(inbox.markProcessed(any(), any())).thenReturn(true);
        when(sagas.findById(sagaId)).thenReturn(Optional.of(finished));

        assertThatThrownBy(() -> handler.handle(
                result(UUID.randomUUID(), InventoryStockResult.STOCK_REJECTED, sagaId, orderId)))
                .isInstanceOf(UnexpectedInventoryResultException.class);

        verify(sagas, never()).update(any());
        verify(orders, never()).update(any());
    }

    private static InventoryStockResult result(UUID messageId, String type, UUID correlationId, UUID orderId) {
        return new InventoryStockResult(messageId, type, 1, correlationId, null, Instant.EPOCH,
                new InventoryStockResult.Payload(orderId, null));
    }
}
