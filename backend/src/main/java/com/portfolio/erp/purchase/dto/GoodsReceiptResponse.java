package com.portfolio.erp.purchase.dto;

import com.portfolio.erp.common.dto.DocLineResponse;
import com.portfolio.erp.purchase.GoodsReceipt;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record GoodsReceiptResponse(Long id, String receiptNo, Long purchaseOrderId, String purchaseOrderNo,
                                   Long warehouseId, String warehouseName, LocalDate receiptDate,
                                   List<DocLineResponse> lines, String createdBy, OffsetDateTime createdAt) {
    public static GoodsReceiptResponse from(GoodsReceipt g) {
        return new GoodsReceiptResponse(g.getId(), g.getReceiptNo(), g.getPurchaseOrder().getId(),
                g.getPurchaseOrder().getOrderNo(), g.getWarehouse().getId(), g.getWarehouse().getName(),
                g.getReceiptDate(), g.getLines().stream().map(l -> DocLineResponse.of(l.getItem(), l.getQuantity())).toList(),
                g.getCreatedBy().getUsername(), g.getCreatedAt());
    }
}
