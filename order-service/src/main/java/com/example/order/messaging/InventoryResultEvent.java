package com.example.order.messaging;

import java.math.BigDecimal;
import java.util.UUID;

/** inventory-events topic'inden gelen cevap olayı. */
public record InventoryResultEvent(UUID orderId, Status status, BigDecimal totalAmount, String reason) {

    public enum Status {
        RESERVED,
        REJECTED
    }
}
