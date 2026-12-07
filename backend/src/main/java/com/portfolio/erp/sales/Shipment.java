package com.portfolio.erp.sales;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.user.User;
import com.portfolio.erp.warehouse.Warehouse;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 출고 전표. 생성 후 수정·삭제하지 않는다 (잘못 처리 시 재고 조정). */
@Entity
@Table(name = "shipments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String shipmentNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SalesOrder salesOrder;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    @Column(nullable = false)
    private LocalDate shipmentDate;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ShipmentLine> lines = new ArrayList<>();

    Shipment(String shipmentNo, SalesOrder so, Warehouse warehouse, LocalDate shipmentDate, User createdBy) {
        this.shipmentNo = shipmentNo;
        this.salesOrder = so;
        this.warehouse = warehouse;
        this.shipmentDate = shipmentDate;
        this.createdBy = createdBy;
    }

    public int getTotalQuantity() {
        return lines.stream().mapToInt(ShipmentLine::getQuantity).sum();
    }
}
