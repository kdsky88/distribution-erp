package com.portfolio.erp.order;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.partner.Partner;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SalesOrder {
    public enum Status {
        DRAFT, CONFIRMED, SHIPPED, CANCELLED;

        boolean canMoveTo(Status to) {
            return switch (to) {
                case CONFIRMED -> this == DRAFT;
                case SHIPPED -> this == CONFIRMED;
                case CANCELLED -> this == DRAFT || this == CONFIRMED;
                case DRAFT -> false;
            };
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String orderNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Partner partner;
    @Column(nullable = false)
    private LocalDate orderDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.DRAFT;
    private long totalAmount;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    public SalesOrder(String orderNo, Partner partner, LocalDate orderDate) {
        this.orderNo = orderNo;
        this.partner = partner;
        this.orderDate = orderDate;
    }

    public void addLine(OrderLine line) {
        lines.add(line);
        totalAmount += line.getAmount();
    }

    public void moveTo(Status to) {
        if (!status.canMoveTo(to)) {
            throw ApiException.conflict("%s 상태의 주문은 %s(으)로 변경할 수 없습니다.".formatted(status, to));
        }
        status = to;
    }
}
