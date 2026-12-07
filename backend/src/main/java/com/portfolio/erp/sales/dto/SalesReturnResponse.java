package com.portfolio.erp.sales.dto;

import com.portfolio.erp.common.dto.DocLineResponse;
import com.portfolio.erp.sales.SalesOrder;
import com.portfolio.erp.sales.SalesReturn;
import com.portfolio.erp.sales.Shipment;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record SalesReturnResponse(Long id, String returnNo, Long shipmentId, String shipmentNo, Long salesOrderId,
                                  String salesOrderNo, Long customerId, String customerName, Long warehouseId,
                                  String warehouseName, LocalDate returnDate, String reason, List<DocLineResponse> lines,
                                  String createdBy, OffsetDateTime createdAt) {
    public static SalesReturnResponse from(SalesReturn r) {
        Shipment sh = r.getShipment();
        SalesOrder so = sh.getSalesOrder();
        return new SalesReturnResponse(r.getId(), r.getReturnNo(), sh.getId(), sh.getShipmentNo(), so.getId(),
                so.getOrderNo(), so.getCustomer().getId(), so.getCustomer().getName(), r.getWarehouse().getId(),
                r.getWarehouse().getName(), r.getReturnDate(), r.getReason(),
                r.getLines().stream().map(l -> DocLineResponse.of(l.getItem(), l.getQuantity())).toList(),
                r.getCreatedBy().getUsername(), r.getCreatedAt());
    }
}
