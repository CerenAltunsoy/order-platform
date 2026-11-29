package com.example.inventory.service;

import com.example.inventory.domain.InsufficientStockException;
import com.example.inventory.domain.ProcessedOrder;
import com.example.inventory.domain.ProcessedOrderRepository;
import com.example.inventory.domain.ProductNotFoundException;
import com.example.inventory.messaging.InventoryResultEvent;
import com.example.inventory.messaging.OrderCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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

/**
 * ReservationService'in sorumluluğu artık sadece akışı yönetmek:
 * idempotency kontrolü, StockReserver'a devretmek ve reddedilen siparişi kaydetmek.
 * Stok hesaplama mantığı StockReserverTest'te test ediliyor.
 */
class ReservationServiceTest {

    private ProcessedOrderRepository processedOrderRepository;
    private StockReserver stockReserver;
    private ReservationService service;

    @BeforeEach
    void setUp() {
        processedOrderRepository = mock(ProcessedOrderRepository.class);
        stockReserver = mock(StockReserver.class);
        when(processedOrderRepository.findById(any())).thenReturn(Optional.empty());
        service = new ReservationService(processedOrderRepository, stockReserver);
    }

    @Test
    void returnsReservedResultFromStockReserver() {
        OrderCreatedEvent event = event();
        var reserved = InventoryResultEvent.reserved(event.orderId(), new BigDecimal("250.00"));
        when(stockReserver.reserve(event)).thenReturn(reserved);

        InventoryResultEvent result = service.process(event);

        assertThat(result).isEqualTo(reserved);
        // Başarılı durumda "işlendi" kaydını StockReserver aynı transaction içinde yazar;
        // ReservationService ikinci bir kayıt yazmamalı.
        verify(processedOrderRepository, never()).save(any());
    }

    @Test
    void rejectsAndRecordsResultWhenStockIsInsufficient() {
        OrderCreatedEvent event = event();
        when(stockReserver.reserve(event)).thenThrow(new InsufficientStockException(2L, "Monitör", 1, 3));

        InventoryResultEvent result = service.process(event);

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
        assertThat(result.reason()).contains("Yetersiz stok");
        assertThat(savedResult().status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
    }

    @Test
    void rejectsAndRecordsResultWhenProductIsUnknown() {
        OrderCreatedEvent event = event();
        when(stockReserver.reserve(event)).thenThrow(new ProductNotFoundException(99L));

        InventoryResultEvent result = service.process(event);

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.REJECTED);
        assertThat(result.reason()).contains("Ürün bulunamadı");
        assertThat(savedResult().orderId()).isEqualTo(event.orderId());
    }

    @Test
    void returnsStoredResultForDuplicateEventWithoutReservingAgain() {
        OrderCreatedEvent event = event();
        var stored = ProcessedOrder.from(InventoryResultEvent.reserved(event.orderId(), new BigDecimal("42.00")));
        when(processedOrderRepository.findById(event.orderId())).thenReturn(Optional.of(stored));

        InventoryResultEvent result = service.process(event);

        assertThat(result.totalAmount()).isEqualByComparingTo("42.00");
        verify(stockReserver, never()).reserve(any());
    }

    private InventoryResultEvent savedResult() {
        ArgumentCaptor<ProcessedOrder> captor = ArgumentCaptor.forClass(ProcessedOrder.class);
        verify(processedOrderRepository).save(captor.capture());
        return captor.getValue().toResultEvent();
    }

    private static OrderCreatedEvent event() {
        return new OrderCreatedEvent(UUID.randomUUID(), "customer-1",
                List.of(new OrderCreatedEvent.Item(1L, 1)), Instant.now());
    }
}
