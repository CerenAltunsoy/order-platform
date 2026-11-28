package com.example.order.api.dto;

import com.example.order.domain.Order;
import com.example.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * API'nin döndüğü (ve Redis'te önbelleklenen) görünüm. Entity'yi doğrudan dışarı açmıyoruz:
 * lazy alanlar, iç alanlar (version) ve şema değişiklikleri API sözleşmesine sızmasın.
 */
public record OrderDto(
        UUID id,
        String customerId,
        OrderStatus status,
        BigDecimal totalAmount,
        String rejectionReason,
        List<ItemDto> items,
        Instant createdAt,
        Instant updatedAt) {

    public record ItemDto(Long productId, int quantity) {
    }

    public static OrderDto from(Order order) {
        return new OrderDto(
                order.getId(),
                order.getCustomerId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getRejectionReason(),
                order.getItems().stream().map(i -> new ItemDto(i.getProductId(), i.getQuantity())).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
