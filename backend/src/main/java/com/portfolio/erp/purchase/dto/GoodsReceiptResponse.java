package com.portfolio.erp.purchase.dto;

import com.portfolio.erp.common.dto.ProcessedDocLineResponse;
import com.portfolio.erp.purchase.GoodsReceipt;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record GoodsReceiptResponse(Long id, String receiptNo, Long purchaseOrderId, String purchaseOrderNo,
                                   Long warehouseId, String warehouseName, LocalDate receiptDate,
                                   List<ProcessedDocLineResponse> lines, String createdBy, OffsetDateTime createdAt) {
    public static GoodsReceiptResponse from(GoodsReceipt g) {
        return new GoodsReceiptResponse(g.getId(), g.getReceiptNo(), g.getPurchaseOrder().getId(),
                g.getPurchaseOrder().getOrderNo(), g.getWarehouse().getId(), g.getWarehouse().getName(),
                g.getReceiptDate(), g.getLines().stream().map(l -> ProcessedDocLineResponse.of(l.getId(), l.getItem(), l.getQuantity(), l.getReturnedQuantity())).toList(),
                g.getCreatedBy().getUsername(), g.getCreatedAt());
    }
}
