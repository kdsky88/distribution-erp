package com.portfolio.erp.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

/** version은 PUT에서 필수. lines는 1개 이상, itemId 중복 불가. */
public record PurchaseOrderRequest(@NotNull Long supplierId, @NotNull LocalDate orderDate, LocalDate dueDate,
                                   @Size(max = 500) String memo, Long version,
                                   @NotEmpty List<@Valid @NotNull Line> lines) {
    public record Line(@NotNull Long itemId, @NotNull @Positive Integer quantity,
                       @NotNull @PositiveOrZero Long unitPrice) {}
}
