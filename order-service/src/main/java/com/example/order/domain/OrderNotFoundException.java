package com.example.order.domain;

import java.util.UUID;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(UUID orderId) {
        super("Sipariş bulunamadı: " + orderId);
    }
}
