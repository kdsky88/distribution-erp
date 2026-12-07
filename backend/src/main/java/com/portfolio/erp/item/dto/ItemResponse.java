package com.portfolio.erp.item.dto;

import com.portfolio.erp.item.Item;

import java.time.OffsetDateTime;

/** totalStock/reservedStock/availableStock은 조회 전용 계산값. availableStock = totalStock − reservedStock (음수 가능). */
public record ItemResponse(Long id, String code, String name, String unit, long purchasePrice, long salesPrice,
                           int safetyStock, int totalStock, int reservedStock, int availableStock, boolean active,
                           OffsetDateTime createdAt) {
    public static ItemResponse of(Item i, int totalStock, int reservedStock) {
        return new ItemResponse(i.getId(), i.getCode(), i.getName(), i.getUnit(), i.getPurchasePrice(),
                i.getSalesPrice(), i.getSafetyStock(), totalStock, reservedStock, totalStock - reservedStock,
                i.isActive(), i.getCreatedAt());
    }
}
