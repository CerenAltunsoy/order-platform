package com.example.order.messaging;

public final class Topics {

    /** order-service yayınlar, inventory-service dinler. */
    public static final String ORDER_EVENTS = "order-events";

    /** inventory-service yayınlar, order-service dinler. */
    public static final String INVENTORY_EVENTS = "inventory-events";

    /** İşlenemeyen inventory mesajlarının düştüğü Dead Letter Topic. */
    public static final String INVENTORY_EVENTS_DLT = INVENTORY_EVENTS + ".DLT";

    private Topics() {
    }
}
