package com.portfolio.erp.stock;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.item.Item;
import com.portfolio.erp.warehouse.Warehouse;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** 창고별 재고 = 수불 이력의 캐시. 행 생성은 StockRepository.ensureRow(네이티브 UPSERT)로만. */
@Entity
@Table(name = "stocks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Warehouse warehouse;
    private int quantity;
    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    /** ADR-05: 패키지 전용. 재고 변경은 StockService.apply 를 통해서만. */
    void change(int delta) {
        this.quantity += delta;
        this.updatedAt = BaseEntity.now();
    }
}
