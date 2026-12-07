package com.portfolio.erp.purchase;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.partner.Partner;
import com.portfolio.erp.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchase_orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrder extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String orderNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Partner supplier;
    @Column(nullable = false)
    private LocalDate orderDate;
    private LocalDate dueDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.DRAFT;
    private long totalAmount;
    private String memo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;
    /** ADR-04: DRAFT 동시 수정은 낙관적 락. */
    @Version
    private long version;
    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo")
    private List<PurchaseOrderLine> lines = new ArrayList<>();
    @OneToMany(mappedBy = "purchaseOrder")
    @OrderBy("id")
    private List<GoodsReceipt> receipts = new ArrayList<>();

    PurchaseOrder(String orderNo, User createdBy) {
        this.orderNo = orderNo;
        this.createdBy = createdBy;
    }

    void setHeader(Partner supplier, LocalDate orderDate, LocalDate dueDate, String memo) {
        status.require(OrderStatus.Action.UPDATE);
        this.supplier = supplier;
        this.orderDate = orderDate;
        this.dueDate = dueDate;
        this.memo = memo;
    }

    void addLine(PurchaseOrderLine line) {
        lines.add(line);
        totalAmount = lines.stream().mapToLong(PurchaseOrderLine::getAmount).sum();
    }

    void clearLines() {
        status.require(OrderStatus.Action.UPDATE);
        lines.clear();
        totalAmount = 0;
    }

    void transition(OrderStatus.Action action) {
        status = status.next(action);
    }

    /** 입고 반영 후: 전 라인 잔량 0이면 COMPLETED, 아니면 PARTIAL. */
    void refreshAfterReceipt() {
        status = OrderStatus.afterProcessing(lines.stream().allMatch(l -> l.getRemainingQuantity() == 0));
    }
}
