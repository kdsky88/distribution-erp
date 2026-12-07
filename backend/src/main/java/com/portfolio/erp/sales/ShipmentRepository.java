package com.portfolio.erp.sales;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface ShipmentRepository extends JpaRepository<Shipment, Long>, JpaSpecificationExecutor<Shipment> {

    /** 월별 매출 = 출고 수량 × 수주 라인 단가 (04 §9). [month "yyyy-MM", amount] */
    @Query(value = """
            SELECT to_char(sh.shipment_date, 'YYYY-MM') AS month, SUM(shl.quantity * sol.unit_price) AS amount
            FROM shipment_lines shl
            JOIN shipments sh ON sh.id = shl.shipment_id
            JOIN sales_order_lines sol ON sol.id = shl.sales_order_line_id
            WHERE sh.shipment_date >= :from
            GROUP BY 1""", nativeQuery = true)
    List<Object[]> monthlyAmounts(LocalDate from);

    /** ADR-20: 반품은 원 전표 행을 먼저 잠가 같은 전표의 동시 반품을 직렬화한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select x from Shipment x where x.id = :id")
    Optional<Shipment> findForUpdate(Long id);
}
