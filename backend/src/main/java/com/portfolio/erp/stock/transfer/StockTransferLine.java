package com.portfolio.erp.stock.transfer;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_transfer_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockTransferLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_transfer_id")
    private StockTransfer transfer;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;

    StockTransferLine(StockTransfer transfer, Item item, int quantity) {
        this.transfer = transfer;
        this.item = item;
        this.quantity = quantity;
    }
}
