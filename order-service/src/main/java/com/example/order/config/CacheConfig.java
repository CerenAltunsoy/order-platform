package com.example.order.config;

import com.example.order.api.dto.OrderDto;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory, ObjectMapper objectMapper) {
        // Tipli JSON serializer: Redis'te okunabilir JSON tutulur. Record'lar final olduğu
        // için GenericJackson2JsonRedisSerializer tip bilgisini yazmaz ve geri okurken
        // LinkedHashMap döner; bu yüzden cache başına tipli serializer kullanıyoruz.
        var orderSerializer = new Jackson2JsonRedisSerializer<>(objectMapper, OrderDto.class);

        RedisCacheConfiguration ordersCache = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .prefixCacheNameWith("order-service:")
                .disableCachingNullValues()
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(orderSerializer));

        return RedisCacheManager.builder(connectionFactory)
                .withCacheConfiguration(CacheNames.ORDERS, ordersCache)
                .transactionAware()
                .build();
    }
}
