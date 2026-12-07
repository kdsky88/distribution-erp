package com.portfolio.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.List;

public record ShipmentRequest(@NotNull Long warehouseId, @NotNull LocalDate shipmentDate,
                             @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long salesOrderLineId, @NotNull @Positive Integer quantity) {}
}
