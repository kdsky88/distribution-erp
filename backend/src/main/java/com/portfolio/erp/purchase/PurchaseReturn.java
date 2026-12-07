package com.portfolio.erp.purchase;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.user.User;
import com.portfolio.erp.warehouse.Warehouse;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** 구매 반품 전표 (07 RT-02). 원 입고 전표 기준, 생성 후 수정·삭제 불가. 발주 상태·입고수량은 바꾸지 않는다(RT-05). */
@Entity
@Table(name = "purchase_returns")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseReturn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String returnNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GoodsReceipt goodsReceipt;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    @Column(nullable = false)
    private LocalDate returnDate;
    @Column(nullable = false)
    private String reason;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt = BaseEntity.now();
    @OneToMany(mappedBy = "purchaseReturn", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<PurchaseReturnLine> lines = new ArrayList<>();

    PurchaseReturn(String returnNo, GoodsReceipt goodsReceipt, Warehouse warehouse, LocalDate returnDate, String reason,
                   User createdBy) {
        this.returnNo = returnNo;
        this.goodsReceipt = goodsReceipt;
        this.warehouse = warehouse;
        this.returnDate = returnDate;
        this.reason = reason;
        this.createdBy = createdBy;
    }
}
