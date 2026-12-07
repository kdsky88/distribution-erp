package com.portfolio.erp.stock;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public final class StockDto {
    private StockDto() {}

    public record Request(@NotNull Long itemId, @NotNull StockMovement.Type type, @NotNull Integer quantity, String note) {}

    public record Response(Long id, Long itemId, String itemName, StockMovement.Type type, int quantity,
                           String note, String createdBy, LocalDateTime createdAt) {
        public static Response from(StockMovement m) {
            return new Response(m.getId(), m.getItem().getId(), m.getItem().getName(), m.getType(), m.getQuantity(),
                    m.getNote(), m.getCreatedBy(), m.getCreatedAt());
        }
    }
}
