package com.example.order.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Outbox tablosundaki bir grup olayı kilitleyip Kafka'ya gönderir.
 * <p>
 * Bu sınıf {@link OutboxPublisher}'dan AYRI bir bean olarak tutuldu. Sebep: @Transactional
 * Spring proxy'si üzerinden çalışır; metodu başka bir bean çağırdığında proxy devreye girer
 * ve transaction gerçekten açılır.
 * <p>
 * Teslim garantisi "at-least-once": Kafka'ya gönderim başarılı olup DB commit'i başarısız
 * olursa aynı olay tekrar gönderilir. Bu yüzden tüketiciler idempotent olmak zorundadır.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxRelay(OutboxEventRepository repository, KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
    }

    /** @return bu turda yayınlanan olay sayısı */
    @Transactional
    public int publishNextBatch(int batchSize) {
        List<OutboxEvent> batch = repository.lockNextBatch(batchSize);
        for (OutboxEvent event : batch) {
            send(event);
            event.markPublished(); // managed entity: commit'te dirty checking ile UPDATE edilir
        }
        if (!batch.isEmpty()) {
            log.info("{} outbox olayı Kafka'ya yayınlandı", batch.size());
        }
        return batch.size();
    }

    private void send(OutboxEvent event) {
        var record = new ProducerRecord<>(event.getTopic(), event.getAggregateId(), event.getPayload());
        record.headers().add("eventType", event.getEventType().getBytes(StandardCharsets.UTF_8));
        try {
            // Senkron bekliyoruz: broker onayı gelmeden olayı "yayınlandı" işaretlemek veri kaybı olur.
            kafkaTemplate.send(record).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox gönderimi kesildi", e);
        } catch (ExecutionException | TimeoutException e) {
            // RuntimeException fırlatınca transaction rollback olur, satırlar
            // yayınlanmamış kalır ve bir sonraki turda tekrar denenir.
            throw new IllegalStateException("Olay Kafka'ya gönderilemedi: " + event.getId(), e);
        }
    }
}
