package com.portfolio.erp.sales.dto;

import com.portfolio.erp.common.dto.DocLineResponse;
import com.portfolio.erp.sales.Shipment;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record ShipmentResponse(Long id, String shipmentNo, Long salesOrderId, String salesOrderNo,
                                   Long warehouseId, String warehouseName, LocalDate shipmentDate,
                                   List<DocLineResponse> lines, String createdBy, OffsetDateTime createdAt) {
    public static ShipmentResponse from(Shipment g) {
        return new ShipmentResponse(g.getId(), g.getShipmentNo(), g.getSalesOrder().getId(),
                g.getSalesOrder().getOrderNo(), g.getWarehouse().getId(), g.getWarehouse().getName(),
                g.getShipmentDate(), g.getLines().stream().map(l -> DocLineResponse.of(l.getItem(), l.getQuantity())).toList(),
                g.getCreatedBy().getUsername(), g.getCreatedAt());
    }
}
