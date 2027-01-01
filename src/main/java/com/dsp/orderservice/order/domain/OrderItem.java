package com.dsp.orderservice.order.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public record OrderItem(UUID productId, int quantity, BigDecimal unitPrice) {

    public OrderItem {
        if (productId == null) {
            throw new InvalidOrderException("productId is required");
        }
        if (quantity <= 0) {
            throw new InvalidOrderException("quantity must be positive");
        }
        if (unitPrice == null || unitPrice.signum() < 0 || unitPrice.stripTrailingZeros().scale() > 2) {
            throw new InvalidOrderException("unitPrice must be >= 0 with at most 2 decimals");
        }
        unitPrice = unitPrice.setScale(2, RoundingMode.UNNECESSARY);
    }

    public BigDecimal subtotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
