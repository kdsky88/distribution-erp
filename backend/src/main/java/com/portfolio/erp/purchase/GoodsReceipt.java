package com.portfolio.erp.purchase;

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

/** 입고 전표. 생성 후 수정·삭제하지 않는다 (잘못 처리 시 재고 조정). */
@Entity
@Table(name = "goods_receipts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GoodsReceipt extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String receiptNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private PurchaseOrder purchaseOrder;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    @Column(nullable = false)
    private LocalDate receiptDate;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    @OneToMany(mappedBy = "goodsReceipt", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<GoodsReceiptLine> lines = new ArrayList<>();

    GoodsReceipt(String receiptNo, PurchaseOrder po, Warehouse warehouse, LocalDate receiptDate, User createdBy) {
        this.receiptNo = receiptNo;
        this.purchaseOrder = po;
        this.warehouse = warehouse;
        this.receiptDate = receiptDate;
        this.createdBy = createdBy;
    }

    public int getTotalQuantity() {
        return lines.stream().mapToInt(GoodsReceiptLine::getQuantity).sum();
    }
}
