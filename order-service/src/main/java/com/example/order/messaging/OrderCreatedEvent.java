package com.example.order.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * order-events topic'ine giden olayın sözleşmesi (contract).
 * <p>
 * Servisler arasında ortak bir "events" kütüphanesi paylaşmak yerine her servis kendi
 * kopyasını tutar. Ortak kütüphane servisleri birbirine bağlar (aynı anda deploy etme
 * zorunluluğu); JSON sözleşmesi ise geriye dönük uyumlu şekilde evrilebilir.
 */
public record OrderCreatedEvent(UUID orderId, String customerId, List<Item> items, Instant occurredAt) {

    public static final String TYPE = "OrderCreated";

    public record Item(Long productId, int quantity) {
    }
}
