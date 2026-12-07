package com.portfolio.erp.stock;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    @Query(value = """
            select m from StockMovement m join fetch m.item
            where (:itemId is null or m.item.id = :itemId) and (:type is null or m.type = :type)
            """,
            countQuery = """
            select count(m) from StockMovement m
            where (:itemId is null or m.item.id = :itemId) and (:type is null or m.type = :type)
            """)
    Page<StockMovement> search(Long itemId, StockMovement.Type type, Pageable pageable);

    boolean existsByItemId(Long itemId);
}
