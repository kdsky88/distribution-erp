package com.portfolio.erp.stock.adjustment.dto;

import com.portfolio.erp.stock.adjustment.StockAdjustment;
import com.portfolio.erp.stock.adjustment.StockAdjustmentLine;

import java.time.OffsetDateTime;
import java.util.List;

public record StockAdjustmentResponse(Long id, String adjustmentNo, Long warehouseId, String warehouseName, String reason,
                                      List<Line> lines, String createdBy, OffsetDateTime createdAt) {
    /** DocLine + 실사 정보. quantity = difference. */
    public record Line(Long itemId, String itemCode, String itemName, String unit, int quantity,
                       int systemQuantity, int countedQuantity, int difference) {
        static Line from(StockAdjustmentLine l) {
            return new Line(l.getItem().getId(), l.getItem().getCode(), l.getItem().getName(), l.getItem().getUnit(),
                    l.getDifference(), l.getSystemQuantity(), l.getCountedQuantity(), l.getDifference());
        }
    }

    public static StockAdjustmentResponse from(StockAdjustment a) {
        return new StockAdjustmentResponse(a.getId(), a.getAdjustmentNo(), a.getWarehouse().getId(),
                a.getWarehouse().getName(), a.getReason(), a.getLines().stream().map(Line::from).toList(),
                a.getCreatedBy().getUsername(), a.getCreatedAt());
    }
}
