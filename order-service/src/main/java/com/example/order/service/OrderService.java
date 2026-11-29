package com.example.order.service;

import com.example.order.api.dto.CreateOrderRequest;
import com.example.order.api.dto.OrderDto;
import com.example.order.config.CacheNames;
import com.example.order.domain.Order;
import com.example.order.domain.OrderItem;
import com.example.order.domain.OrderNotFoundException;
import com.example.order.domain.OrderRepository;
import com.example.order.messaging.InventoryResultEvent;
import com.example.order.messaging.OrderCreatedEvent;
import com.example.order.messaging.Topics;
import com.example.order.outbox.OutboxEvent;
import com.example.order.outbox.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OrderService(OrderRepository orderRepository,
                        OutboxEventRepository outboxEventRepository,
                        ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Siparişi ve "OrderCreated" olayını TEK bir DB transaction'ında kaydeder.
     * <p>
     * Burada doğrudan kafkaTemplate.send() çağırsaydık "dual write" problemi olurdu:
     * DB commit olup Kafka'ya gönderim başarısız olursa (ya da tersi) sistem tutarsız kalır.
     * Outbox ile ya ikisi birden yazılır ya hiçbiri.
     */
    @Transactional
    public OrderDto createOrder(CreateOrderRequest request) {
        List<OrderItem> items = request.items().stream()
                .map(i -> new OrderItem(i.productId(), i.quantity()))
                .toList();

        Order order = orderRepository.save(Order.create(request.customerId(), items));

        var event = new OrderCreatedEvent(
                order.getId(),
                order.getCustomerId(),
                order.getItems().stream()
                        .map(i -> new OrderCreatedEvent.Item(i.getProductId(), i.getQuantity()))
                        .toList(),
                Instant.now());

        outboxEventRepository.save(OutboxEvent.of(
                "Order", order.getId().toString(), OrderCreatedEvent.TYPE, Topics.ORDER_EVENTS, toJson(event)));

        log.info("Sipariş oluşturuldu: id={}, müşteri={}, kalem sayısı={}", order.getId(), order.getCustomerId(), items.size());
        return OrderDto.from(order);
    }

    /**
     * Sipariş detayı sık okunur (frontend durumu polling ile sorgular), bu yüzden
     * cache-aside deseniyle Redis'te önbelleklenir: önce cache'e bakılır, yoksa DB'den
     * okunup cache'e yazılır.
     */
    @Cacheable(cacheNames = CacheNames.ORDERS, key = "#orderId")
    @Transactional(readOnly = true)
    public OrderDto getOrder(UUID orderId) {
        return orderRepository.findById(orderId)
                .map(OrderDto::from)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderDto> listRecentOrders() {
        return orderRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(OrderDto::from)
                .toList();
    }

    /**
     * Saga'nın son adımı: stok servisinin cevabına göre siparişi onaylar veya reddeder.
     * <p>
     * Idempotent: aynı olay Kafka'dan iki kez gelirse (at-least-once teslim) sipariş artık
     * PENDING olmadığı için ikinci mesaj sessizce yok sayılır.
     */
    @CacheEvict(cacheNames = CacheNames.ORDERS, key = "#event.orderId()")
    @Transactional
    public void applyInventoryResult(InventoryResultEvent event) {
        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Bilinmeyen sipariş için stok cevabı geldi, yok sayılıyor: {}", event.orderId());
            return;
        }
        if (!order.isPending()) {
            log.info("Sipariş {} zaten {} durumunda, tekrar gelen olay yok sayıldı", order.getId(), order.getStatus());
            return;
        }

        switch (event.status()) {
            case RESERVED -> order.confirm(event.totalAmount());
            case REJECTED -> order.reject(event.reason());
        }
        log.info("Sipariş {} -> {}", order.getId(), order.getStatus());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Olay JSON'a çevrilemedi", e);
        }
    }
}
