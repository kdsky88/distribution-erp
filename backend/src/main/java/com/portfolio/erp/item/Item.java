package com.portfolio.erp.item;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String code;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String unit;
    private long unitPrice;
    private int safetyStock;
    private int currentStock;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    public Item(String code, String name, String unit, long unitPrice, int safetyStock) {
        update(code, name, unit, unitPrice, safetyStock);
    }

    public void update(String code, String name, String unit, long unitPrice, int safetyStock) {
        this.code = code;
        this.name = name;
        this.unit = unit;
        this.unitPrice = unitPrice;
        this.safetyStock = safetyStock;
    }

    /** 입출고(StockService)에서만 호출. */
    public void changeStock(int delta) {
        this.currentStock += delta;
    }
}
