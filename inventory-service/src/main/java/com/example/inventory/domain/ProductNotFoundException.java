package com.example.inventory.domain;

public class ProductNotFoundException extends ReservationException {

    public ProductNotFoundException(Long productId) {
        super("Ürün bulunamadı: " + productId);
    }
}
