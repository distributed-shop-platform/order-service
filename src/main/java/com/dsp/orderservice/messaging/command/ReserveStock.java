package com.dsp.orderservice.messaging.command;

import java.util.List;
import java.util.UUID;

public record ReserveStock(UUID orderId, List<Item> items) {

    public static final String TYPE = "ReserveStock";
    public static final int VERSION = 1;
    public static final String TOPIC = "inventory.commands";

    public record Item(UUID productId, int quantity) {
    }
}
