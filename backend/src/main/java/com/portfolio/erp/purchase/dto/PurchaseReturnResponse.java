package com.portfolio.erp.purchase.dto;

import com.portfolio.erp.common.dto.DocLineResponse;
import com.portfolio.erp.purchase.GoodsReceipt;
import com.portfolio.erp.purchase.PurchaseOrder;
import com.portfolio.erp.purchase.PurchaseReturn;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseReturnResponse(Long id, String returnNo, Long goodsReceiptId, String goodsReceiptNo,
                                     Long purchaseOrderId, String purchaseOrderNo, Long supplierId, String supplierName,
                                     Long warehouseId, String warehouseName, LocalDate returnDate, String reason,
                                     List<DocLineResponse> lines, String createdBy, OffsetDateTime createdAt) {
    public static PurchaseReturnResponse from(PurchaseReturn r) {
        GoodsReceipt gr = r.getGoodsReceipt();
        PurchaseOrder po = gr.getPurchaseOrder();
        return new PurchaseReturnResponse(r.getId(), r.getReturnNo(), gr.getId(), gr.getReceiptNo(), po.getId(),
                po.getOrderNo(), po.getSupplier().getId(), po.getSupplier().getName(), r.getWarehouse().getId(),
                r.getWarehouse().getName(), r.getReturnDate(), r.getReason(),
                r.getLines().stream().map(l -> DocLineResponse.of(l.getItem(), l.getQuantity())).toList(),
                r.getCreatedBy().getUsername(), r.getCreatedAt());
    }
}
