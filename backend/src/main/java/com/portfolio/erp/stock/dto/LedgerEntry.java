package com.portfolio.erp.stock.dto;

import com.portfolio.erp.stock.LedgerType;
import com.portfolio.erp.stock.RefType;

import java.time.OffsetDateTime;

public record LedgerEntry(Long id, Long itemId, String itemName, Long warehouseId, String warehouseName,
                          LedgerType type, int quantityChange, int balanceAfter, RefType refType, Long refId,
                          String refNo, String createdBy, OffsetDateTime createdAt) {}
