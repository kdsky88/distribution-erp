package com.portfolio.erp.stock;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.item.Item;
import com.portfolio.erp.user.User;
import com.portfolio.erp.warehouse.Warehouse;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** 수불 이력. append-only. */
@Entity
@Table(name = "stock_ledger")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockLedger {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LedgerType type;
    private int quantityChange;
    private int balanceAfter;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefType refType;
    private Long refId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt = BaseEntity.now();

    StockLedger(Stock stock, LedgerType type, int quantityChange, RefType refType, Long refId, User createdBy) {
        this.item = stock.getItem();
        this.warehouse = stock.getWarehouse();
        this.type = type;
        this.quantityChange = quantityChange;
        this.balanceAfter = stock.getQuantity();
        this.refType = refType;
        this.refId = refId;
        this.createdBy = createdBy;
    }
}
