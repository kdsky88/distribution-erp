package com.portfolio.erp.sales;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "sales_return_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SalesReturnLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesReturn salesReturn;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ShipmentLine shipmentLine;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;

    SalesReturnLine(SalesReturn salesReturn, ShipmentLine shipmentLine, int quantity) {
        this.salesReturn = salesReturn;
        this.shipmentLine = shipmentLine;
        this.item = shipmentLine.getItem();
        this.quantity = quantity;
    }
}
