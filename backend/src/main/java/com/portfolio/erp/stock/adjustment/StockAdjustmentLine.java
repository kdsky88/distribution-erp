package com.portfolio.erp.stock.adjustment;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_adjustment_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockAdjustmentLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_adjustment_id")
    private StockAdjustment adjustment;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int systemQuantity;
    private int countedQuantity;
    private int difference;

    StockAdjustmentLine(StockAdjustment adjustment, Item item, int systemQuantity, int countedQuantity) {
        this.adjustment = adjustment;
        this.item = item;
        this.systemQuantity = systemQuantity;
        this.countedQuantity = countedQuantity;
        this.difference = countedQuantity - systemQuantity;
    }
}
