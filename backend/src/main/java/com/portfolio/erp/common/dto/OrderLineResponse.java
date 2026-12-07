package com.portfolio.erp.common.dto;

public record OrderLineResponse(Long id, int lineNo, Long itemId, String itemCode, String itemName, String unit,
                                int quantity, long unitPrice, long amount, int processedQuantity,
                                int remainingQuantity) {}
