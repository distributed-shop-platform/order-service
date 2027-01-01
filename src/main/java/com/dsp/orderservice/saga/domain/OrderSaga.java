package com.dsp.orderservice.saga.domain;

import java.util.UUID;

/** Internal process state of an order, independent from its business status. */
public final class OrderSaga {

    private final UUID id;
    private final UUID orderId;
    private SagaStatus status;
    private SagaStep step;

    private OrderSaga(UUID id, UUID orderId, SagaStatus status, SagaStep step) {
        this.id = id;
        this.orderId = orderId;
        this.status = status;
        this.step = step;
    }

    public static OrderSaga start(UUID id, UUID orderId) {
        return new OrderSaga(id, orderId, SagaStatus.RUNNING, SagaStep.INVENTORY);
    }

    public static OrderSaga restore(UUID id, UUID orderId, SagaStatus status, SagaStep step) {
        return new OrderSaga(id, orderId, status, step);
    }

    public void inventoryReserved() {
        advance(SagaStep.INVENTORY, SagaStep.PAYMENT);
    }

    public boolean awaitingInventory() {
        return status == SagaStatus.RUNNING && step == SagaStep.INVENTORY;
    }

    public void paymentAuthorized() {
        advance(SagaStep.PAYMENT, SagaStep.SHIPPING);
    }

    public void shipmentCreated() {
        advance(SagaStep.SHIPPING, SagaStep.DONE);
        status = SagaStatus.COMPLETED;
    }

    /** A failure in the first step has nothing to compensate. */
    public void stepFailed(SagaStep failedStep) {
        require(SagaStatus.RUNNING, failedStep);
        status = failedStep == SagaStep.INVENTORY ? SagaStatus.FAILED : SagaStatus.COMPENSATING;
    }

    public void compensationCompleted() {
        require(SagaStatus.COMPENSATING, step);
        status = SagaStatus.FAILED;
    }

    private void advance(SagaStep expected, SagaStep next) {
        require(SagaStatus.RUNNING, expected);
        step = next;
    }

    private void require(SagaStatus expectedStatus, SagaStep expectedStep) {
        if (status != expectedStatus || step != expectedStep) {
            throw new IllegalStateException("Saga " + id + " is " + status + "/" + step
                    + ", expected " + expectedStatus + "/" + expectedStep);
        }
    }

    public UUID id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public SagaStatus status() {
        return status;
    }

    public SagaStep step() {
        return step;
    }
}
