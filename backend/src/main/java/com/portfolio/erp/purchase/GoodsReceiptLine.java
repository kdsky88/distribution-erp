package com.portfolio.erp.purchase;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "goods_receipt_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GoodsReceiptLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GoodsReceipt goodsReceipt;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PurchaseOrderLine purchaseOrderLine;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;

    GoodsReceiptLine(GoodsReceipt receipt, PurchaseOrderLine poLine, int quantity) {
        this.goodsReceipt = receipt;
        this.purchaseOrderLine = poLine;
        this.item = poLine.getItem();
        this.quantity = quantity;
    }
}
