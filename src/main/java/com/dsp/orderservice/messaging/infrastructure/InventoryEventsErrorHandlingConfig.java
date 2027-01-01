package com.dsp.orderservice.messaging.infrastructure;

import com.dsp.orderservice.messaging.event.InventoryStockResult;
import com.dsp.orderservice.saga.application.UnexpectedInventoryResultException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
class InventoryEventsErrorHandlingConfig {

    static final String DEAD_LETTER_TOPIC = InventoryStockResult.TOPIC + ".dlt";

    @Bean
    CommonErrorHandler inventoryEventsErrorHandler(KafkaOperations<?, ?> kafkaOperations) {
        var recoverer = new DeadLetterPublishingRecoverer(kafkaOperations,
                (record, exception) -> new TopicPartition(DEAD_LETTER_TOPIC, -1));
        // Errores técnicos: tres reintentos, esperando 1, 2 y 4 segundos.
        var backOff = new ExponentialBackOff();
        backOff.setInitialInterval(1000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxAttempts(3);
        var errorHandler = new DefaultErrorHandler(recoverer, backOff);
        // Un mensaje inválido o inesperado no mejorará con reintentos.
        errorHandler.addNotRetryableExceptions(UnexpectedInventoryResultException.class);
        return errorHandler;
    }
}
