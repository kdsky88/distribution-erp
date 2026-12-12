package com.portfolio.erp.stock;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface StockRepository extends JpaRepository<Stock, Long> {

    /** ADR-03: 증가 방향은 잠그기 전에 행을 보장한다. */
    @Modifying
    @Query(value = """
            INSERT INTO stocks (item_id, warehouse_id, quantity, updated_at) VALUES (:itemId, :warehouseId, 0, now())
            ON CONFLICT (item_id, warehouse_id) DO NOTHING""", nativeQuery = true)
    void ensureRow(Long itemId, Long warehouseId);

    /**
     * ADR-03: 한 쿼리에서 (품목ID, 창고ID) 오름차순으로 잠가 교착을 피한다 (ORDER BY … FOR NO KEY UPDATE).
     * Hibernate 6.6(PostgreSQL)은 PESSIMISTIC_WRITE를 FOR NO KEY UPDATE로 렌더링하므로, 다른 트랜잭션이 stock_ledger 등을
     * INSERT하며 거는 FK 검사(FOR KEY SHARE)와는 서로 막지 않는다 (ItemRepository.lockAll 참고).
     * ponytail: itemIds × warehouseIds 곱집합을 잠근다. 업무상 필요한 행과 같거나 약간 넓다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from Stock s
            where s.item.id in :itemIds and s.warehouse.id in :warehouseIds
            order by s.item.id, s.warehouse.id""")
    List<Stock> lockAll(Collection<Long> itemIds, Collection<Long> warehouseIds);

    @Query("select s.item.id, sum(s.quantity) from Stock s where s.item.id in :itemIds group by s.item.id")
    List<Object[]> sumByItem(Collection<Long> itemIds);

    /** ADR-19: 예약수량 = Σ(수량 − 출고수량), CONFIRMED·PARTIAL 수주 라인. 수주 엔티티에 의존하지 않으려고 네이티브. */
    @Query(value = """
            SELECT sol.item_id, SUM(sol.quantity - sol.shipped_quantity)
            FROM sales_order_lines sol JOIN sales_orders so ON so.id = sol.sales_order_id
            WHERE so.status IN ('CONFIRMED', 'PARTIAL') AND sol.item_id IN (:itemIds)
            GROUP BY sol.item_id""", nativeQuery = true)
    List<Object[]> reservedByItem(Collection<Long> itemIds);

    @Query("select s from Stock s join fetch s.warehouse where s.item.id in :itemIds order by s.warehouse.id")
    List<Stock> findWithWarehouseByItemIds(Collection<Long> itemIds);

    String STOCK_ROWS_WHERE = """
            FROM items i LEFT JOIN stocks s ON s.item_id = i.id
            WHERE (lower(i.code) LIKE :pattern ESCAPE '\\' OR lower(i.name) LIKE :pattern ESCAPE '\\')
              AND (CAST(:warehouseId AS BIGINT) IS NULL
                   OR EXISTS (SELECT 1 FROM stocks s2 WHERE s2.item_id = i.id AND s2.warehouse_id = CAST(:warehouseId AS BIGINT)))
            GROUP BY i.id, i.safety_stock, i.active
            HAVING (:lowStockOnly = FALSE OR (i.active AND COALESCE(SUM(s.quantity), 0) < i.safety_stock))
            """;

    /** 재고 현황 집계 (ADR-12: 집계는 네이티브). lowStockOnly는 활성 품목만. */
    @Query(value = "SELECT i.id " + STOCK_ROWS_WHERE + " ORDER BY i.id DESC LIMIT :limit OFFSET :offset", nativeQuery = true)
    List<Long> findStockItemIds(String pattern, Long warehouseId, boolean lowStockOnly, int limit, long offset);

    @Query(value = "SELECT count(*) FROM (SELECT i.id " + STOCK_ROWS_WHERE + ") t", nativeQuery = true)
    long countStockItems(String pattern, Long warehouseId, boolean lowStockOnly);
}
