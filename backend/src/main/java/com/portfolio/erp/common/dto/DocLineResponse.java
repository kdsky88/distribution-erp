package com.portfolio.erp.common.dto;

import com.portfolio.erp.item.Item;

public record DocLineResponse(Long itemId, String itemCode, String itemName, String unit, int quantity) {
    public static DocLineResponse of(Item item, int quantity) {
        return new DocLineResponse(item.getId(), item.getCode(), item.getName(), item.getUnit(), quantity);
    }
}
