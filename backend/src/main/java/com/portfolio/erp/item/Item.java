package com.portfolio.erp.item;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.item.dto.ItemRequest;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String code;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String unit;
    private long purchasePrice;
    private long salesPrice;
    private int safetyStock;
    private boolean active = true;

    public Item(ItemRequest r) {
        this.code = r.code().trim();
        update(r);
    }

    /** code는 생성 후 변경 불가. active null이면 유지. */
    public void update(ItemRequest r) {
        this.name = r.name();
        this.unit = r.unit();
        this.purchasePrice = r.purchasePrice();
        this.salesPrice = r.salesPrice();
        this.safetyStock = r.safetyStock();
        if (r.active() != null) this.active = r.active();
    }
}
