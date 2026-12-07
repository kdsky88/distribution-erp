package com.portfolio.erp.order;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesOrder order;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;
    private long unitPrice;
    private long amount;

    public OrderLine(SalesOrder order, Item item, int quantity, long unitPrice) {
        this.order = order;
        this.item = item;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.amount = quantity * unitPrice;
    }
}
