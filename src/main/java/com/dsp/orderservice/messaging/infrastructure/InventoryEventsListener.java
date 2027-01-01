package com.dsp.orderservice.messaging.infrastructure;

import com.dsp.orderservice.messaging.event.InventoryStockResult;
import com.dsp.orderservice.saga.application.InventoryResultHandler;
import com.dsp.orderservice.saga.application.UnexpectedInventoryResultException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class InventoryEventsListener {

    private final ObjectMapper objectMapper;
    private final InventoryResultHandler handler;

    InventoryEventsListener(ObjectMapper objectMapper, InventoryResultHandler handler) {
        this.objectMapper = objectMapper;
        this.handler = handler;
    }

    // Spring Kafka llama a este método cuando el consumidor recibe un mensaje del topic.
    @KafkaListener(topics = InventoryStockResult.TOPIC)
    void onInventoryResult(ConsumerRecord<String, String> record) {
        handler.handle(parse(record.value()));
    }

    private InventoryStockResult parse(String json) {
        if (json == null) {
            throw new UnexpectedInventoryResultException("Inventory message has no value");
        }
        try {
            return objectMapper.readValue(json, InventoryStockResult.class);
        } catch (JacksonException e) {
            throw new UnexpectedInventoryResultException("Invalid inventory message", e);
        }
    }
}
