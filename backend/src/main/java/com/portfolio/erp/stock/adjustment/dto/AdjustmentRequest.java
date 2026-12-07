package com.portfolio.erp.stock.adjustment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record AdjustmentRequest(@NotNull Long warehouseId, @NotBlank @Size(max = 500) String reason,
                                @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long itemId, @NotNull @PositiveOrZero Integer countedQuantity) {}
}
