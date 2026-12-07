package com.portfolio.erp.stock.transfer;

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

@Entity
@Table(name = "stock_transfers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockTransfer extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String transferNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse fromWarehouse;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse toWarehouse;
    @Column(nullable = false)
    private LocalDate transferDate;
    private String memo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<StockTransferLine> lines = new ArrayList<>();

    StockTransfer(String transferNo, Warehouse from, Warehouse to, LocalDate transferDate, String memo, User createdBy) {
        this.transferNo = transferNo;
        this.fromWarehouse = from;
        this.toWarehouse = to;
        this.transferDate = transferDate;
        this.memo = memo;
        this.createdBy = createdBy;
    }
}
