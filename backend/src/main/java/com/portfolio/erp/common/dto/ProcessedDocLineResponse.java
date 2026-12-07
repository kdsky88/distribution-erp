package com.portfolio.erp.common.dto;

import com.portfolio.erp.item.Item;

/** 입고·출고 전표 라인: DocLine + 라인 id(반품 대상 지정) + 반품 누계 (07 §5.2). */
public record ProcessedDocLineResponse(Long id, Long itemId, String itemCode, String itemName, String unit, int quantity,
                                       int returnedQuantity) {
    public static ProcessedDocLineResponse of(Long id, Item item, int quantity, int returnedQuantity) {
        return new ProcessedDocLineResponse(id, item.getId(), item.getCode(), item.getName(), item.getUnit(), quantity,
                returnedQuantity);
    }
}
