package com.example.order.domain;

public enum OrderStatus {
    /** Sipariş alındı, stok servisinden cevap bekleniyor. */
    PENDING,
    /** Stok ayrıldı, sipariş onaylandı. */
    CONFIRMED,
    /** Stok yetersiz veya ürün yok; sipariş reddedildi. */
    REJECTED
}
