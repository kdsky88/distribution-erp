package com.portfolio.erp.warehouse.dto;

import com.portfolio.erp.warehouse.Warehouse;

public record WarehouseResponse(Long id, String code, String name, String address, boolean active) {
    public static WarehouseResponse from(Warehouse w) {
        return new WarehouseResponse(w.getId(), w.getCode(), w.getName(), w.getAddress(), w.isActive());
    }
}
