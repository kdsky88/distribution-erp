package com.portfolio.erp.warehouse;

import com.portfolio.erp.common.BaseEntity;
import com.portfolio.erp.warehouse.dto.WarehouseRequest;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "warehouses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Warehouse extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String code;
    @Column(nullable = false)
    private String name;
    private String address;
    private boolean active = true;

    public Warehouse(WarehouseRequest r) {
        this.code = r.code().trim();
        update(r);
    }

    public void update(WarehouseRequest r) {
        this.name = r.name();
        this.address = r.address();
        if (r.active() != null) this.active = r.active();
    }
}
