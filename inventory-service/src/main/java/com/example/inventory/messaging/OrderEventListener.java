package com.example.inventory.messaging;

import com.example.inventory.service.ReservationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final ObjectMapper objectMapper;
    private final ReservationService reservationService;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OrderEventListener(ObjectMapper objectMapper,
                              ReservationService reservationService,
                              KafkaTemplate<String, String> kafkaTemplate) {
        this.objectMapper = objectMapper;
        this.reservationService = reservationService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = Topics.ORDER_EVENTS, groupId = "inventory-service")
    public void onOrderEvent(ConsumerRecord<String, String> record) throws Exception {
        String eventType = header(record, "eventType");
        if (!OrderCreatedEvent.TYPE.equals(eventType)) {
            // Topic'e ileride başka olay tipleri (OrderCancelled vb.) eklenebilir.
            log.debug("İlgilenmediğimiz olay tipi atlandı: {}", eventType);
            return;
        }

        OrderCreatedEvent event = objectMapper.readValue(record.value(), OrderCreatedEvent.class);
        InventoryResultEvent result = reservationService.process(event);

        // Key = orderId: aynı siparişe ait cevaplar aynı partition'a gider, sıra korunur.
        // Gönderim başarısız olursa exception fırlar, offset commit edilmez ve mesaj tekrar
        // işlenir. Tekrarda ReservationService kayıtlı sonucu döndüğü için stok iki kez düşmez.
        kafkaTemplate.send(Topics.INVENTORY_EVENTS, result.orderId().toString(), objectMapper.writeValueAsString(result))
                .get(10, TimeUnit.SECONDS);
    }

    private static String header(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
