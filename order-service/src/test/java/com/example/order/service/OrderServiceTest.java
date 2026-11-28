package com.example.order.service;

import com.example.order.api.dto.CreateOrderRequest;
import com.example.order.api.dto.OrderDto;
import com.example.order.domain.Order;
import com.example.order.domain.OrderItem;
import com.example.order.domain.OrderRepository;
import com.example.order.domain.OrderStatus;
import com.example.order.messaging.InventoryResultEvent;
import com.example.order.messaging.Topics;
import com.example.order.outbox.OutboxEvent;
import com.example.order.outbox.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private OrderRepository orderRepository;
    private OutboxEventRepository outboxEventRepository;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        outboxEventRepository = mock(OutboxEventRepository.class);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        orderService = new OrderService(orderRepository, outboxEventRepository, new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void createOrder_savesPendingOrderAndWritesOutboxEvent() {
        var request = new CreateOrderRequest("customer-1", List.of(new CreateOrderRequest.Item(1L, 2)));

        OrderDto result = orderService.createOrder(request);

        assertThat(result.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(result.totalAmount()).isNull();

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(captor.capture());
        OutboxEvent outbox = captor.getValue();
        assertThat(outbox.getTopic()).isEqualTo(Topics.ORDER_EVENTS);
        assertThat(outbox.getAggregateId()).isEqualTo(result.id().toString());
        assertThat(outbox.getPayload()).contains("\"productId\":1").contains("\"quantity\":2");
    }

    @Test
    void applyInventoryResult_confirmsPendingOrder() {
        Order order = Order.create("customer-1", List.of(new OrderItem(1L, 2)));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        orderService.applyInventoryResult(new InventoryResultEvent(
                order.getId(), InventoryResultEvent.Status.RESERVED, new BigDecimal("199.80"), null));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("199.80");
    }

    @Test
    void applyInventoryResult_ignoresDuplicateEvent() {
        Order order = Order.create("customer-1", List.of(new OrderItem(1L, 2)));
        order.reject("Stok yetersiz");
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        orderService.applyInventoryResult(new InventoryResultEvent(
                order.getId(), InventoryResultEvent.Status.RESERVED, new BigDecimal("10.00"), null));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
    }
}
