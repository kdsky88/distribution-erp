package com.portfolio.erp.purchase.dto;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.dto.DocSummary;
import com.portfolio.erp.common.dto.OrderLineResponse;
import com.portfolio.erp.purchase.PurchaseOrder;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseOrderResponse(Long id, String orderNo, Long supplierId, String supplierName, LocalDate orderDate,
                                    LocalDate dueDate, OrderStatus status, long totalAmount, String memo,
                                    List<OrderLineResponse> lines, List<DocSummary> receipts, String createdBy,
                                    OffsetDateTime createdAt, long version) {

    /** 목록 응답은 lines/receipts 빈 배열 (04 §9). */
    public static PurchaseOrderResponse summary(PurchaseOrder po) {
        return of(po, List.of(), List.of());
    }

    public static PurchaseOrderResponse detail(PurchaseOrder po) {
        return of(po,
                po.getLines().stream().map(l -> new OrderLineResponse(l.getId(), l.getLineNo(), l.getItem().getId(),
                        l.getItem().getCode(), l.getItem().getName(), l.getItem().getUnit(), l.getQuantity(),
                        l.getUnitPrice(), l.getAmount(), l.getReceivedQuantity(), l.getRemainingQuantity())).toList(),
                po.getReceipts().stream().map(r -> new DocSummary(r.getId(), r.getReceiptNo(), r.getReceiptDate(),
                        r.getWarehouse().getName(), r.getTotalQuantity())).toList());
    }

    private static PurchaseOrderResponse of(PurchaseOrder po, List<OrderLineResponse> lines, List<DocSummary> receipts) {
        return new PurchaseOrderResponse(po.getId(), po.getOrderNo(), po.getSupplier().getId(), po.getSupplier().getName(),
                po.getOrderDate(), po.getDueDate(), po.getStatus(), po.getTotalAmount(), po.getMemo(), lines, receipts,
                po.getCreatedBy().getUsername(), po.getCreatedAt(), po.getVersion());
    }
}
