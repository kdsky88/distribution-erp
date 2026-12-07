package com.portfolio.erp.dashboard.dto;

import com.portfolio.erp.stock.dto.StockRow;

import java.util.List;

public record DashboardSummary(long itemCount, long partnerCount, long warehouseCount, long openPurchaseOrders,
                               long openSalesOrders, List<StockRow> lowStockItems, List<Monthly> monthly) {
    public record Monthly(String month, long purchaseAmount, long salesAmount) {}
}
