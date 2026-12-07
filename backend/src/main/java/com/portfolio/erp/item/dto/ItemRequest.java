package com.portfolio.erp.item.dto;

import com.portfolio.erp.common.OnCreate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** code는 POST에서만 필수, PUT에서는 무시. active는 생략 시 생성=true / 수정=유지. */
public record ItemRequest(
        @NotBlank(groups = OnCreate.class) @Size(max = 30) String code,
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 20) String unit,
        @NotNull @PositiveOrZero Long purchasePrice,
        @NotNull @PositiveOrZero Long salesPrice,
        @NotNull @PositiveOrZero Integer safetyStock,
        Boolean active) {}
