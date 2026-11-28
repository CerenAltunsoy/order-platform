package com.example.inventory.messaging;

public final class Topics {

    public static final String ORDER_EVENTS = "order-events";
    public static final String ORDER_EVENTS_DLT = ORDER_EVENTS + ".DLT";
    public static final String INVENTORY_EVENTS = "inventory-events";

    private Topics() {
    }
}
