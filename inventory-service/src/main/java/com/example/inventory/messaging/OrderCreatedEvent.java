package com.example.inventory.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * order-service'in yayınladığı olayın BU servisteki kopyası.
 * ignoreUnknown: order-service olaya yeni alan eklerse bu servis bozulmaz
 * (tolerant reader / geriye dönük uyumluluk).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderCreatedEvent(UUID orderId, String customerId, List<Item> items, Instant occurredAt) {

    public static final String TYPE = "OrderCreated";

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(Long productId, int quantity) {
    }
}
