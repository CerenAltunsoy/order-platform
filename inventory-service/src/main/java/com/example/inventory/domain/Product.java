package com.example.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private int stock;

    /**
     * Optimistic locking. Aynı ürünü iki consumer thread'i aynı anda düşmeye çalışırsa
     * ikinci UPDATE "WHERE version = ?" koşulunu sağlayamaz ve
     * ObjectOptimisticLockingFailureException alır. Kafka error handler mesajı tekrar dener.
     * Bu sayede "lost update" (kayıp güncelleme) olmaz.
     */
    @Version
    private long version;

    protected Product() {
        // JPA için
    }

    public Product(String name, BigDecimal price, int stock) {
        this.name = name;
        this.price = price;
        this.stock = stock;
    }

    public void decreaseStock(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Miktar pozitif olmalı: " + quantity);
        }
        if (stock < quantity) {
            throw new InsufficientStockException(id, name, stock, quantity);
        }
        stock -= quantity;
    }

    public BigDecimal priceFor(int quantity) {
        return price.multiply(BigDecimal.valueOf(quantity));
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getStock() {
        return stock;
    }
}
