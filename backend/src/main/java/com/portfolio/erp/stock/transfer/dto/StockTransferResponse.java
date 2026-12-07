package com.portfolio.erp.stock.transfer.dto;

import com.portfolio.erp.common.dto.DocLineResponse;
import com.portfolio.erp.stock.transfer.StockTransfer;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record StockTransferResponse(Long id, String transferNo, Long fromWarehouseId, String fromWarehouseName,
                                    Long toWarehouseId, String toWarehouseName, LocalDate transferDate, String memo,
                                    List<DocLineResponse> lines, String createdBy, OffsetDateTime createdAt) {
    public static StockTransferResponse from(StockTransfer t) {
        return new StockTransferResponse(t.getId(), t.getTransferNo(), t.getFromWarehouse().getId(),
                t.getFromWarehouse().getName(), t.getToWarehouse().getId(), t.getToWarehouse().getName(),
                t.getTransferDate(), t.getMemo(),
                t.getLines().stream().map(l -> DocLineResponse.of(l.getItem(), l.getQuantity())).toList(),
                t.getCreatedBy().getUsername(), t.getCreatedAt());
    }
}
