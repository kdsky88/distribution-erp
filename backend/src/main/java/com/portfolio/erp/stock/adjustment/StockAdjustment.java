package com.portfolio.erp.stock.adjustment;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.user.User;
import com.portfolio.erp.warehouse.Warehouse;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 조정 한 건 = 한 창고의 여러 품목 실사 결과. */
@Entity
@Table(name = "stock_adjustments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockAdjustment extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String adjustmentNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    @Column(nullable = false)
    private String reason;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @OneToMany(mappedBy = "adjustment", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<StockAdjustmentLine> lines = new ArrayList<>();

    StockAdjustment(String adjustmentNo, Warehouse warehouse, String reason, User createdBy) {
        this.adjustmentNo = adjustmentNo;
        this.warehouse = warehouse;
        this.reason = reason;
        this.createdBy = createdBy;
    }
}
