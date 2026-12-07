package com.portfolio.erp.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.List;

public record ReceiptRequest(@NotNull Long warehouseId, @NotNull LocalDate receiptDate,
                             @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long purchaseOrderLineId, @NotNull @Positive Integer quantity) {}
}
