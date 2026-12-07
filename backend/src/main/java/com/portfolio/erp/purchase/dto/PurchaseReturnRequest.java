package com.portfolio.erp.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

/** warehouseId 생략 시 원 입고 전표의 창고 (07 RT-03). */
public record PurchaseReturnRequest(Long warehouseId, @NotNull LocalDate returnDate, @NotBlank @Size(max = 500) String reason,
                                    @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long goodsReceiptLineId, @NotNull @Positive Integer quantity) {}
}
