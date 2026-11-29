package com.example.inventory.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.inventory.domain.ProcessedOrder;
import com.example.inventory.domain.ProcessedOrderRepository;
import com.example.inventory.domain.Product;
import com.example.inventory.domain.ProductNotFoundException;
import com.example.inventory.messaging.InventoryResultEvent;
import com.example.inventory.messaging.OrderCreatedEvent;
import com.example.inventory.domain.ProductRepository;


@Component
public class StockReserver {

    private final ProductRepository productRepository;
    private final ProcessedOrderRepository processedOrderRepository;

    public StockReserver(ProductRepository productRepository, ProcessedOrderRepository processedOrderRepository) {
        this.productRepository = productRepository;
        this.processedOrderRepository = processedOrderRepository;
    }

    @Transactional
    public InventoryResultEvent reserve(OrderCreatedEvent event) {
        BigDecimal total = BigDecimal.ZERO;
        for (var item : event.items()) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ProductNotFoundException(item.productId()));
            product.decreaseStock(item.quantity());   // save() gerekmez: dirty checking
            total = total.add(product.priceFor(item.quantity()));
        }
        var result = InventoryResultEvent.reserved(event.orderId(), total);
        processedOrderRepository.save(ProcessedOrder.from(result));  // AYNI transaction'da
        return result;
    }
}
