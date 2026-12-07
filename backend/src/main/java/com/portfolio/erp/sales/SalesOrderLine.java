package com.portfolio.erp.sales;

import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "sales_order_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SalesOrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesOrder salesOrder;
    private int lineNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;
    private long unitPrice;
    private long amount;
    private int shippedQuantity;

    SalesOrderLine(SalesOrder so, int lineNo, Item item, int quantity, long unitPrice) {
        this.salesOrder = so;
        this.lineNo = lineNo;
        this.item = item;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.amount = (long) quantity * unitPrice;
    }

    public int getRemainingQuantity() {
        return quantity - shippedQuantity;
    }

    /** 과출고 불허 (DB CHECK가 2차 방어선). */
    void ship(int qty) {
        if (qty > getRemainingQuantity()) {
            throw BusinessException.invalid("출고 수량이 잔량을 초과합니다: %s (잔량 %d, 요청 %d)"
                    .formatted(item.getName(), getRemainingQuantity(), qty));
        }
        shippedQuantity += qty;
    }
}
