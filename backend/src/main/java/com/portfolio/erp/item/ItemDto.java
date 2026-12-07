package com.portfolio.erp.item;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDateTime;

public final class ItemDto {
    private ItemDto() {}

    public record Request(@NotBlank String code, @NotBlank String name, @NotBlank String unit,
                          @NotNull @PositiveOrZero Long unitPrice, @NotNull @PositiveOrZero Integer safetyStock) {}

    public record Response(Long id, String code, String name, String unit, long unitPrice,
                           int safetyStock, int currentStock, LocalDateTime createdAt) {
        public static Response from(Item i) {
            return new Response(i.getId(), i.getCode(), i.getName(), i.getUnit(), i.getUnitPrice(),
                    i.getSafetyStock(), i.getCurrentStock(), i.getCreatedAt());
        }
    }
}
