package com.example.inventory.domain;

import com.example.inventory.messaging.InventoryResultEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Idempotent consumer kaydı: hangi sipariş işlendi ve sonucu ne oldu. */
@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {

    @Id
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InventoryResultEvent.Status status;

    private BigDecimal totalAmount;

    private String reason;

    @Column(nullable = false)
    private Instant processedAt;

    protected ProcessedOrder() {
        // JPA için
    }

    public static ProcessedOrder from(InventoryResultEvent result) {
        ProcessedOrder p = new ProcessedOrder();
        p.orderId = result.orderId();
        p.status = result.status();
        p.totalAmount = result.totalAmount();
        p.reason = result.reason();
        p.processedAt = Instant.now();
        return p;
    }

    public InventoryResultEvent toResultEvent() {
        return new InventoryResultEvent(orderId, status, totalAmount, reason);
    }
}
