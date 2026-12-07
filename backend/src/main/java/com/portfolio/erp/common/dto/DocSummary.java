package com.portfolio.erp.common.dto;

import java.time.LocalDate;

/** 주문 상세의 입고/출고 전표 요약. */
public record DocSummary(Long id, String no, LocalDate date, String warehouseName, int totalQuantity) {}
