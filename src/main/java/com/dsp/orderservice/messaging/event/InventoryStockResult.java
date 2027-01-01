package com.dsp.orderservice.messaging.event;

import java.time.Instant;
import java.util.UUID;

/** Inbound message from inventory.events (PROVISIONAL contract, see specs/001-reserve-stock). */
public record InventoryStockResult(
        UUID messageId,
        String messageType,
        int schemaVersion,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        Payload payload) {

    public static final String STOCK_RESERVED = "StockReserved";
    public static final String STOCK_REJECTED = "StockRejected";
    public static final String TOPIC = "inventory.events";
    public static final int VERSION = 1;

    public record Payload(UUID orderId, String reason) {
    }
}
