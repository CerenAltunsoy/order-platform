package com.example.order.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * İstekte fiyat YOK: fiyatın sahibi inventory-service'tir. İstemciden gelen fiyata
 * güvenmek, kullanıcının fiyatı kendisinin belirlemesine izin vermek demektir.
 */
public record CreateOrderRequest(
        @NotBlank @Size(max = 100) String customerId,
        @NotEmpty @Size(max = 20) List<@Valid Item> items) {

    public record Item(
            @NotNull Long productId,
            @Min(1) @Max(100) int quantity) {
    }
}
