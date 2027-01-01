package com.dsp.orderservice.messaging.command;

import java.time.Instant;
import java.util.UUID;

public record CommandEnvelope<T>(
        UUID messageId,
        String messageType,
        int schemaVersion,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        T payload) {
}
