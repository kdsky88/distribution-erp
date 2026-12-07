package com.portfolio.erp.warehouse.dto;

import com.portfolio.erp.common.OnCreate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** code는 POST에서만 필수, PUT에서는 무시. */
public record WarehouseRequest(@NotBlank(groups = OnCreate.class) @Size(max = 30) String code,
                               @NotBlank @Size(max = 100) String name, @Size(max = 200) String address,
                               Boolean active) {}
