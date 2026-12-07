package com.portfolio.erp.sales.dto;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.dto.DocSummary;
import com.portfolio.erp.common.dto.OrderLineResponse;
import com.portfolio.erp.sales.SalesOrder;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record SalesOrderResponse(Long id, String orderNo, Long customerId, String customerName, LocalDate orderDate,
                                    LocalDate dueDate, OrderStatus status, long totalAmount, String memo,
                                    List<OrderLineResponse> lines, List<DocSummary> shipments, String createdBy,
                                    OffsetDateTime createdAt, long version) {

    /** 목록 응답은 lines/shipments 빈 배열 (04 §9). */
    public static SalesOrderResponse summary(SalesOrder so) {
        return of(so, List.of(), List.of());
    }

    public static SalesOrderResponse detail(SalesOrder so) {
        return of(so,
                so.getLines().stream().map(l -> new OrderLineResponse(l.getId(), l.getLineNo(), l.getItem().getId(),
                        l.getItem().getCode(), l.getItem().getName(), l.getItem().getUnit(), l.getQuantity(),
                        l.getUnitPrice(), l.getAmount(), l.getShippedQuantity(), l.getRemainingQuantity())).toList(),
                so.getShipments().stream().map(r -> new DocSummary(r.getId(), r.getShipmentNo(), r.getShipmentDate(),
                        r.getWarehouse().getName(), r.getTotalQuantity())).toList());
    }

    private static SalesOrderResponse of(SalesOrder so, List<OrderLineResponse> lines, List<DocSummary> shipments) {
        return new SalesOrderResponse(so.getId(), so.getOrderNo(), so.getCustomer().getId(), so.getCustomer().getName(),
                so.getOrderDate(), so.getDueDate(), so.getStatus(), so.getTotalAmount(), so.getMemo(), lines, shipments,
                so.getCreatedBy().getUsername(), so.getCreatedAt(), so.getVersion());
    }
}
