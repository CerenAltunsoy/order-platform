package com.example.order.config;

import com.example.order.messaging.Topics;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    @Value("${app.kafka.partitions:3}")
    private int partitions;

    @Value("${app.kafka.replication-factor:1}")
    private short replicationFactor;

    // NewTopic bean'leri: uygulama açılırken KafkaAdmin bu topic'ler yoksa oluşturur.
    // Her servis kendi YAYINLADIĞI topic'i tanımlar.
    @Bean
    public NewTopic orderEventsTopic() {
        return TopicBuilder.name(Topics.ORDER_EVENTS).partitions(partitions).replicas(replicationFactor).build();
    }

    // DLT, kaynak topic ile aynı partition sayısına sahip olmalı: recoverer mesajı
    // varsayılan olarak aynı partition numarasına yazar.
    @Bean
    public NewTopic inventoryEventsDltTopic() {
        return TopicBuilder.name(Topics.INVENTORY_EVENTS_DLT).partitions(partitions).replicas(replicationFactor).build();
    }

    /**
     * Listener hata verirse: 1 sn arayla 3 kez tekrar dene, yine olmazsa mesajı
     * "<topic>.DLT" topic'ine yaz ve devam et. Böylece tek bir bozuk mesaj partition'ı
     * sonsuza kadar tıkamaz. Spring Boot bu bean'i listener container'lara otomatik bağlar.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaOperations<String, String> kafkaOperations) {
        var recoverer = new DeadLetterPublishingRecoverer(kafkaOperations);
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        // JSON bozuksa tekrar denemek anlamsız: doğrudan DLT'ye.
        handler.addNotRetryableExceptions(JsonProcessingException.class);
        return handler;
    }
}
