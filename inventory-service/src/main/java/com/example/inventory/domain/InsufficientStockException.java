package com.example.inventory.domain;

public class InsufficientStockException extends ReservationException {

    public InsufficientStockException(Long productId, String productName, int available, int requested) {
        super("Yetersiz stok: '%s' (id=%d) için istenen %d, mevcut %d"
                .formatted(productName, productId, requested, available));
    }
}
