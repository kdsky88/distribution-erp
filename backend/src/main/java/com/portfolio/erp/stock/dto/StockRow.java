package com.portfolio.erp.stock.dto;

import java.util.List;

public record StockRow(Long itemId, String itemCode, String itemName, String unit, int safetyStock, int totalQuantity,
                       List<ByWarehouse> byWarehouse) {
    public record ByWarehouse(Long warehouseId, String warehouseName, int quantity) {}
}
