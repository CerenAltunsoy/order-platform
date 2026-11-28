package com.example.inventory.messaging;

import java.math.BigDecimal;
import java.util.UUID;

public record InventoryResultEvent(UUID orderId, Status status, BigDecimal totalAmount, String reason) {

    public enum Status {
        RESERVED,
        REJECTED
    }

    public static InventoryResultEvent reserved(UUID orderId, BigDecimal totalAmount) {
        return new InventoryResultEvent(orderId, Status.RESERVED, totalAmount, null);
    }

    public static InventoryResultEvent rejected(UUID orderId, String reason) {
        return new InventoryResultEvent(orderId, Status.REJECTED, null, reason);
    }
}
