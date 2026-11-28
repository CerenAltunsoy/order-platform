package com.example.order.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Outbox tablosunu periyodik olarak tarar (polling publisher).
 * Alternatif: Debezium gibi bir CDC aracıyla Postgres WAL'ını okuyup Kafka'ya aktarmak.
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRelay relay;
    private final int batchSize;

    public OutboxPublisher(OutboxRelay relay, @Value("${app.outbox.batch-size:50}") int batchSize) {
        this.relay = relay;
        this.batchSize = batchSize;
    }

    // fixedDelay: bir tur bittikten sonra bekler; turlar üst üste binmez.
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:500}")
    public void publishPending() {
        try {
            int published;
            do {
                published = relay.publishNextBatch(batchSize);
            } while (published == batchSize); // birikme varsa beklemeden devam et
        } catch (RuntimeException e) {
            log.warn("Outbox yayını başarısız, bir sonraki turda tekrar denenecek: {}", e.getMessage());
        }
    }
}
