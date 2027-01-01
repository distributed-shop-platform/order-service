package com.dsp.orderservice.saga.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderSagaTest {

    private final OrderSaga saga = OrderSaga.start(UUID.randomUUID(), UUID.randomUUID());

    @Test
    void completesThroughTheHappyPath() {
        saga.inventoryReserved();
        saga.paymentAuthorized();
        saga.shipmentCreated();

        assertThat(saga.status()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(saga.step()).isEqualTo(SagaStep.DONE);
    }

    @Test
    void rejectsTransitionsFromAnotherStep() {
        assertThatThrownBy(saga::paymentAuthorized).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> saga.stepFailed(SagaStep.PAYMENT)).isInstanceOf(IllegalStateException.class);
        assertThat(saga.step()).isEqualTo(SagaStep.INVENTORY);
    }

    @Test
    void firstStepFailureFailsDirectlyButLaterFailuresCompensate() {
        saga.stepFailed(SagaStep.INVENTORY);
        assertThat(saga.status()).isEqualTo(SagaStatus.FAILED);

        OrderSaga other = OrderSaga.start(UUID.randomUUID(), UUID.randomUUID());
        other.inventoryReserved();
        other.stepFailed(SagaStep.PAYMENT);
        assertThat(other.status()).isEqualTo(SagaStatus.COMPENSATING);
        other.compensationCompleted();
        assertThat(other.status()).isEqualTo(SagaStatus.FAILED);
    }
}
