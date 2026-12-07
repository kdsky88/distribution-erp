package com.portfolio.erp.warehouse;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    boolean existsByCode(String code);

    List<Warehouse> findByActive(boolean active, Sort sort);

    long countByActiveTrue();
}
