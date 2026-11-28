package com.example.inventory.domain;

/** Stok ayırmanın iş kuralı gereği reddedildiği durumların ortak üst tipi. */
public abstract class ReservationException extends RuntimeException {

    protected ReservationException(String message) {
        super(message);
    }
}
