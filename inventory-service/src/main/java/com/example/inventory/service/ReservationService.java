package com.example.inventory.service;

import com.example.inventory.domain.ProcessedOrder;
import com.example.inventory.domain.ProcessedOrderRepository;
import com.example.inventory.domain.Product;
import com.example.inventory.domain.ProductNotFoundException;
import com.example.inventory.domain.ProductRepository;
import com.example.inventory.domain.ReservationException;
import com.example.inventory.messaging.InventoryResultEvent;
import com.example.inventory.messaging.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Bir siparişin tüm kalemleri için stok ayırır.
 * <p>
 * İş kuralı: "ya hep ya hiç". Kalemlerden biri bile karşılanamıyorsa sipariş reddedilir
 * ve hiçbir üründen stok düşülmez.
 */
@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ProductRepository productRepository;
    private final ProcessedOrderRepository processedOrderRepository;
    private final StockReserver stockReserver;

    public ReservationService(ProductRepository productRepository, ProcessedOrderRepository processedOrderRepository, StockReserver stockReserver) {
        this.productRepository = productRepository;
        this.processedOrderRepository = processedOrderRepository;
        this.stockReserver = stockReserver;
    }

    /**
     * Siparişi işler ve stok servisinin cevabını döner.
     * Aynı sipariş daha önce işlendiyse (Kafka'dan tekrar gelen mesaj) stok tekrar
     * düşülmez; kayıtlı sonuç aynen döndürülür.
     */
    public InventoryResultEvent process(OrderCreatedEvent event) {
        Optional<ProcessedOrder> alreadyProcessed = processedOrderRepository.findById(event.orderId());
        if (alreadyProcessed.isPresent()) {
            log.info("Sipariş {} daha önce işlenmiş, kayıtlı sonuç tekrar gönderiliyor", event.orderId());
            return alreadyProcessed.get().toResultEvent();
        }

        try {
            return stockReserver.reserve(event); // proxy üzerinden → gerçek transaction
        } catch (ReservationException e) {
            // exception proxy'den çıktı → rollback oldu, hiçbir stok değişmedi
            var result = InventoryResultEvent.rejected(event.orderId(), e.getMessage());
            processedOrderRepository.save(ProcessedOrder.from(result));
            return result;
        }
    }

}
