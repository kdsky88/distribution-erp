package com.portfolio.erp.stock.transfer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

public record TransferRequest(@NotNull Long fromWarehouseId, @NotNull Long toWarehouseId, @NotNull LocalDate transferDate,
                              @Size(max = 500) String memo, @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long itemId, @NotNull @Positive Integer quantity) {}
}
