package com.dsp.orderservice.saga.application;

import com.dsp.orderservice.messaging.event.InboxRepository;
import com.dsp.orderservice.messaging.event.InventoryStockResult;
import com.dsp.orderservice.order.application.OrderNotFoundException;
import com.dsp.orderservice.order.application.OrderRepository;
import com.dsp.orderservice.order.domain.Order;
import com.dsp.orderservice.order.domain.OrderStatus;
import com.dsp.orderservice.saga.domain.OrderSaga;
import com.dsp.orderservice.saga.domain.SagaStep;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica la respuesta de Inventory (reservado o rechazado) a la Saga y al pedido.
 * <p>
 * Lo invoca el listener de Kafka. Cada mensaje se procesa en una sola transacción de base de datos,
 * de modo que el cambio de estado y la marca de "mensaje procesado" (inbox) se confirman o se revierten juntos.
 */
@Service
public class InventoryResultHandler {

    private static final Logger log = LoggerFactory.getLogger(InventoryResultHandler.class);

    private final InboxRepository inbox;
    private final SagaRepository sagas;
    private final OrderRepository orders;
    private final Clock clock;

    public InventoryResultHandler(InboxRepository inbox, SagaRepository sagas, OrderRepository orders, Clock clock) {
        this.inbox = inbox;
        this.sagas = sagas;
        this.orders = orders;
        this.clock = clock;
    }

    /**
     * Procesa una respuesta de Inventory de forma idempotente.
     * <p>
     * Flujo: valida el mensaje, descarta duplicados con el inbox, localiza la Saga por correlationId,
     * comprueba que siga esperando a Inventory, aplica el resultado y guarda la Saga.
     * Si algo no cuadra se lanza {@link UnexpectedInventoryResultException}; la transacción se revierte
     * y el error handler de Kafka decide si reintenta o envía el mensaje a la DLT.
     *
     * @param result mensaje deserializado de {@code inventory.events}
     */
    @Transactional
    public void handle(InventoryStockResult result) {
        validate(result);

        // Primero se marca el mensaje como procesado. Si ya estaba marcado, es un duplicado (reentrega de Kafka)
        // y no se vuelve a aplicar nada. Si la transacción falla más adelante, la marca también se revierte.
        if (!inbox.markProcessed(result.messageId(), clock.instant())) {
            log.info("Duplicate inventory message ignored messageId={}", result.messageId());
            return;
        }

        // correlationId es el id de la Saga: así se encuentra la Saga que envió ReserveStock.
        OrderSaga saga = sagas.findById(result.correlationId()).orElseThrow(() ->
                new UnexpectedInventoryResultException("Saga not found correlationId=" + result.correlationId()));
        UUID orderId = result.payload().orderId();
        if (!saga.orderId().equals(orderId)) {
            throw new UnexpectedInventoryResultException("Saga " + saga.id() + " does not belong to order " + orderId);
        }
        if (!saga.awaitingInventory()) {
            throw new UnexpectedInventoryResultException("Saga " + saga.id() + " is " + saga.status() + "/"
                    + saga.step() + " and does not expect " + result.messageType());
        }

        // Reservado: la Saga avanza al paso de pago. Rechazado: se cancela el pedido y la Saga termina en FAILED.
        switch (result.messageType()) {
            case InventoryStockResult.STOCK_RESERVED -> saga.inventoryReserved();
            case InventoryStockResult.STOCK_REJECTED -> {
                Order order = orders.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
                if (order.status() != OrderStatus.PROCESSING) {
                    throw new UnexpectedInventoryResultException("Order " + orderId + " is " + order.status());
                }
                order.cancel();
                saga.stepFailed(SagaStep.INVENTORY);
                orders.update(order);
            }
            default -> throw new UnexpectedInventoryResultException("Unknown message type " + result.messageType());
        }
        // Un solo punto de guardado: la Saga queda con el nuevo estado dentro de la misma transacción.
        sagas.update(saga);
        log.info("Inventory result applied messageType={} orderId={} correlationId={}",
                result.messageType(), orderId, result.correlationId());
    }

    /**
     * Comprueba que el mensaje tenga los campos mínimos y la versión de esquema soportada.
     * Un mensaje inválido no se reintenta: la excepción manda el mensaje a la DLT.
     *
     * @param result mensaje a validar
     * @throws UnexpectedInventoryResultException si falta algún campo requerido o la versión no es la soportada
     */
    private static void validate(InventoryStockResult result) {
        if (result == null || result.messageId() == null || result.correlationId() == null || result.payload() == null
                || result.payload().orderId() == null || result.messageType() == null) {
            throw new UnexpectedInventoryResultException("Inventory message misses required fields");
        }
        if (result.schemaVersion() != InventoryStockResult.VERSION) {
            throw new UnexpectedInventoryResultException("Unsupported schemaVersion " + result.schemaVersion());
        }
    }
}
