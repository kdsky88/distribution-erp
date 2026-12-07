package com.portfolio.erp.item.dto;

import com.portfolio.erp.item.Item;

import java.time.OffsetDateTime;

public record ItemResponse(Long id, String code, String name, String unit, long purchasePrice, long salesPrice,
                           int safetyStock, int totalStock, boolean active, OffsetDateTime createdAt) {
    public static ItemResponse of(Item i, int totalStock) {
        return new ItemResponse(i.getId(), i.getCode(), i.getName(), i.getUnit(), i.getPurchasePrice(),
                i.getSalesPrice(), i.getSafetyStock(), totalStock, i.isActive(), i.getCreatedAt());
    }
}
