package com.portfolio.erp.sales;

import com.portfolio.erp.common.error.BusinessException;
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
    /** 반품 누계 카운터 (ADR-20). 반품 처리로만 증가, DB CHECK(0..quantity)가 2차 방어선. */
    private int returnedQuantity;

    ShipmentLine(Shipment shipment, SalesOrderLine poLine, int quantity) {
        this.shipment = shipment;
        this.salesOrderLine = poLine;
        this.item = poLine.getItem();
        this.quantity = quantity;
    }

    public int getReturnableQuantity() {
        return quantity - returnedQuantity;
    }

    void addReturned(int qty) {
        if (qty > getReturnableQuantity()) {
            throw BusinessException.invalid("반품 수량이 반품 가능 수량을 초과합니다: %s (가능 %d, 요청 %d)"
                    .formatted(item.getName(), getReturnableQuantity(), qty));
        }
        returnedQuantity += qty;
    }
}
