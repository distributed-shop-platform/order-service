package com.dsp.orderservice.messaging.command;

/** Stores a command to be relayed to Kafka; must be called inside the business transaction. */
public interface CommandOutbox {

    void append(String topic, String aggregateType, String aggregateId, CommandEnvelope<?> envelope);
}
