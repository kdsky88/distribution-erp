package com.portfolio.erp.purchase;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "purchase_return_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseReturnLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PurchaseReturn purchaseReturn;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GoodsReceiptLine goodsReceiptLine;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;

    PurchaseReturnLine(PurchaseReturn purchaseReturn, GoodsReceiptLine goodsReceiptLine, int quantity) {
        this.purchaseReturn = purchaseReturn;
        this.goodsReceiptLine = goodsReceiptLine;
        this.item = goodsReceiptLine.getItem();
        this.quantity = quantity;
    }
}
