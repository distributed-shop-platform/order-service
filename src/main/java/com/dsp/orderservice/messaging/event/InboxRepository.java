package com.dsp.orderservice.messaging.event;

import java.time.Instant;
import java.util.UUID;

public interface InboxRepository {

    /** Records the message; returns false if it was already processed. */
    boolean markProcessed(UUID messageId, Instant processedAt);
}
