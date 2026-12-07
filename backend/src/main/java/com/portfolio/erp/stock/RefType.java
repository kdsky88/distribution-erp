package com.portfolio.erp.stock;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 수불 이력의 원천 전표 (다형 참조). table/noColumn은 refNo 조회용 고정값. */
@Getter
@RequiredArgsConstructor
public enum RefType {
    GOODS_RECEIPT("goods_receipts", "receipt_no"),
    SHIPMENT("shipments", "shipment_no"),
    STOCK_TRANSFER("stock_transfers", "transfer_no"),
    STOCK_ADJUSTMENT("stock_adjustments", "adjustment_no"),
    SALES_RETURN("sales_returns", "return_no"),
    PURCHASE_RETURN("purchase_returns", "return_no");

    private final String table;
    private final String noColumn;
}
