package com.portfolio.erp.stock.dto;

import java.util.List;

/** availableQuantity = totalQuantity − reservedQuantity (음수 가능: 조정으로 실물이 줄어든 경우, 07 RS-06). */
public record StockRow(Long itemId, String itemCode, String itemName, String unit, int safetyStock, int totalQuantity,
                       int reservedQuantity, int availableQuantity, List<ByWarehouse> byWarehouse) {
    public record ByWarehouse(Long warehouseId, String warehouseName, int quantity) {}
}
