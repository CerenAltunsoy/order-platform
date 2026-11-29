package com.example.inventory.service;

import com.example.inventory.domain.InsufficientStockException;
import com.example.inventory.domain.ProcessedOrder;
import com.example.inventory.domain.ProcessedOrderRepository;
import com.example.inventory.domain.Product;
import com.example.inventory.domain.ProductNotFoundException;
import com.example.inventory.domain.ProductRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * StockReserver'ın iş mantığını (stok düşme, toplam hesaplama, hata fırlatma) test eder.
 * <p>
 * DİKKAT: Bu bir birim testi; Spring proxy'si ve veritabanı yok. Bu yüzden burada
 * "exception fırlayınca önceki kalemlerin stoğu geri alınıyor mu?" sorusunu test
 * EDEMEYİZ: rollback'i veritabanı yapar. O garanti ancak gerçek bir Spring context ve
 * veritabanıyla (ör. @SpringBootTest + Testcontainers) yazılan entegrasyon testinde
 * doğrulanabilir.
 */
class StockReserverTest {

    private ProductRepository productRepository;
    private ProcessedOrderRepository processedOrderRepository;
    private StockReserver stockReserver;

    @BeforeEach
    void setUp() {
        productRepository = mock(ProductRepository.class);
        processedOrderRepository = mock(ProcessedOrderRepository.class);
        stockReserver = new StockReserver(productRepository, processedOrderRepository);
    }

    @Test
    void reservesStockCalculatesTotalAndRecordsResult() {
        Product keyboard = new Product("Klavye", new BigDecimal("100.00"), 10);
        Product mouse = new Product("Mouse", new BigDecimal("50.00"), 5);
        when(productRepository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findById(2L)).thenReturn(Optional.of(mouse));

        OrderCreatedEvent event = event(item(1L, 2), item(2L, 1));
        InventoryResultEvent result = stockReserver.reserve(event);

        assertThat(result.status()).isEqualTo(InventoryResultEvent.Status.RESERVED);
        assertThat(result.totalAmount()).isEqualByComparingTo("250.00");
        assertThat(keyboard.getStock()).isEqualTo(8);
        assertThat(mouse.getStock()).isEqualTo(4);

        ArgumentCaptor<ProcessedOrder> captor = ArgumentCaptor.forClass(ProcessedOrder.class);
        verify(processedOrderRepository).save(captor.capture());
        assertThat(captor.getValue().toResultEvent()).isEqualTo(result);
    }

    @Test
    void throwsWhenStockIsInsufficientAndRecordsNothing() {
        Product keyboard = new Product("Klavye", new BigDecimal("100.00"), 10);
        Product monitor = new Product("Monitör", new BigDecimal("500.00"), 1);
        when(productRepository.findById(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findById(2L)).thenReturn(Optional.of(monitor));

        assertThatThrownBy(() -> stockReserver.reserve(event(item(1L, 2), item(2L, 3))))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Monitör");

        // Exception, "işlendi" kaydı yazılmadan önce fırlamalı. (Klavyenin bellekteki
        // stoğu burada 8'e düşmüş görünür; gerçek ortamda bunu transaction rollback'i geri alır.)
        verify(processedOrderRepository, never()).save(any());
    }

    @Test
    void throwsWhenProductIsUnknown() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stockReserver.reserve(event(item(99L, 1))))
                .isInstanceOf(ProductNotFoundException.class);

        verify(processedOrderRepository, never()).save(any());
    }

    private static OrderCreatedEvent event(OrderCreatedEvent.Item... items) {
        return new OrderCreatedEvent(UUID.randomUUID(), "customer-1", List.of(items), Instant.now());
    }

    private static OrderCreatedEvent.Item item(Long productId, int quantity) {
        return new OrderCreatedEvent.Item(productId, quantity);
    }
}
