package com.example.inventory.service;

import com.example.inventory.domain.ProcessedOrder;
import com.example.inventory.domain.ProcessedOrderRepository;
import com.example.inventory.domain.Product;
import com.example.inventory.domain.ProductRepository;
import com.example.inventory.messaging.InventoryResultEvent;
import com.example.inventory.messaging.OrderCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationServiceTest {

    private ProductRepository productRepository;
    private ProcessedOrderRepository processedOrderRepository;
    private ReservationService service;
    private StockReserver stockReserver;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        processedOrderRepository = mock(ProcessedOrderRepository.class);
        stockReserver = mock(StockReserver.class);
        when(processedOrderRepository.findById(any())).thenReturn(Optional.empty());
        service = new ReservationService(productRepository, processedOrderRepository, stockReserver);
    }

    @Test
    void reservesStockAndCalculatesTotal() {
        Product keyboard = new Product("Klavye", new BigDecimal("100.00"), 10);
        Product mouse = new Product("Mouse", new BigDecimal("50.00"), 5);
        when(productRepository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findById(2L)).thenReturn(Optional.of(mouse));

        InventoryResultEvent result = service.process(event(item(1L, 2), item(2L, 1)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.RESERVED);
        assertThat(result.totalAmount()).isEqualByComparingTo("250.00");
        assertThat(keyboard.getStock()).isEqualTo(8);
        assertThat(mouse.getStock()).isEqualTo(4);
    }

    @Test
    void rejectsWhenStockIsInsufficient() {
        Product keyboard = new Product("Klavye", new BigDecimal("100.00"), 10);
        Product monitor = new Product("Monitör", new BigDecimal("500.00"), 1);
        when(productRepository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findById(2L)).thenReturn(Optional.of(monitor));

        InventoryResultEvent result = service.process(event(item(1L, 2), item(2L, 3)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
        assertThat(result.reason()).contains("Yetersiz stok");
    }

    @Test
    void rejectsUnknownProduct() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        InventoryResultEvent result = service.process(event(item(99L, 1)));

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
    }

    @Test
    void returnsStoredResultForDuplicateEvent() {
        UUID orderId = UUID.randomUUID();
        var stored = ProcessedOrder.from(InventoryResultEvent.reserved(orderId, new BigDecimal("42.00")));
        when(processedOrderRepository.findById(orderId)).thenReturn(Optional.of(stored));

        InventoryResultEvent result = service.process(new OrderCreatedEvent(orderId, "c1", List.of(item(1L, 1)), Instant.now()));

        assertThat(result.totalAmount()).isEqualByComparingTo("42.00");
        verify(productRepository, never()).findById(any());
    }

    private static OrderCreatedEvent event(OrderCreatedEvent.Item... items) {
        return new OrderCreatedEvent(UUID.randomUUID(), "customer-1", List.of(items), Instant.now());
    }

    private static OrderCreatedEvent.Item item(Long productId, int quantity) {
        return new OrderCreatedEvent.Item(productId, quantity);
    }
}
