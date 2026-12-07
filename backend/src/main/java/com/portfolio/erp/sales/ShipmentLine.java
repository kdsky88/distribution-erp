package com.portfolio.erp.sales;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "shipment_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipmentLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Shipment shipment;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesOrderLine salesOrderLine;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    private int quantity;

    ShipmentLine(Shipment shipment, SalesOrderLine poLine, int quantity) {
        this.shipment = shipment;
        this.salesOrderLine = poLine;
        this.item = poLine.getItem();
        this.quantity = quantity;
    }
}
