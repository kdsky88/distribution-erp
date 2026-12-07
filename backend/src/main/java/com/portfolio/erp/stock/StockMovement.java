package com.portfolio.erp.stock;

import com.portfolio.erp.item.Item;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {
    public enum Type { IN, OUT, ADJUST }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;
    /** IN/OUT은 양수, ADJUST는 증감(음수 가능). */
    private int quantity;
    private String note;
    private String createdBy;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    public StockMovement(Item item, Type type, int quantity, String note, String createdBy) {
        this.item = item;
        this.type = type;
        this.quantity = quantity;
        this.note = note;
        this.createdBy = createdBy;
    }
}
