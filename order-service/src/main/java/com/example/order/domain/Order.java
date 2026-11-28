package com.example.order.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Sipariş aggregate root'u.
 * <p>
 * Durum geçişleri (PENDING -> CONFIRMED / REJECTED) setter'larla değil, anlamlı domain
 * metotlarıyla yapılır. Böylece "onaylanmış siparişi tekrar reddetmek" gibi geçersiz
 * geçişler tek bir yerde engellenir.
 */
@Entity
@Table(name = "orders")
public class Order {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    /** Fiyatı stok servisi belirler; bu yüzden sipariş onaylanana kadar null'dır. */
    private BigDecimal totalAmount;

    private String rejectionReason;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant updatedAt;

    /** Optimistic locking: aynı satırı iki işlem aynı anda güncellerse biri hata alır. */
    @Version
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
        // JPA için
    }

    public static Order create(String customerId, List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Sipariş en az bir kalem içermeli");
        }
        Order order = new Order();
        // ID'yi veritabanı yerine uygulama üretiyor: outbox olayına aynı ID'yi
        // kayıt anında koyabilmek için.
        order.id = UUID.randomUUID();
        order.customerId = customerId;
        order.status = OrderStatus.PENDING;
        order.createdAt = Instant.now();
        items.forEach(order::addItem);
        return order;
    }

    private void addItem(OrderItem item) {
        item.attachTo(this);
        items.add(item);
    }

    public void confirm(BigDecimal totalAmount) {
        requirePending();
        this.status = OrderStatus.CONFIRMED;
        this.totalAmount = totalAmount;
        this.updatedAt = Instant.now();
    }

    public void reject(String reason) {
        requirePending();
        this.status = OrderStatus.REJECTED;
        this.rejectionReason = reason;
        this.updatedAt = Instant.now();
    }

    public boolean isPending() {
        return status == OrderStatus.PENDING;
    }

    private void requirePending() {
        if (!isPending()) {
            throw new IllegalStateException("Sipariş " + id + " zaten " + status + " durumunda");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
