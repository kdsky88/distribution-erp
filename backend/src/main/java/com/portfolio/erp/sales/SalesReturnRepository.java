package com.portfolio.erp.sales;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface SalesReturnRepository extends JpaRepository<SalesReturn, Long>, JpaSpecificationExecutor<SalesReturn> {

    /** 월별 판매반품 금액 = 반품수량 × 원 수주 라인 단가, 반품일 기준 (07 §5.3). [month "yyyy-MM", amount] */
    @Query(value = """
            SELECT to_char(sr.return_date, 'YYYY-MM') AS month, SUM(srl.quantity * sol.unit_price) AS amount
            FROM sales_return_lines srl
            JOIN sales_returns sr ON sr.id = srl.sales_return_id
            JOIN shipment_lines shl ON shl.id = srl.shipment_line_id
            JOIN sales_order_lines sol ON sol.id = shl.sales_order_line_id
            WHERE sr.return_date >= :from
            GROUP BY 1""", nativeQuery = true)
    List<Object[]> monthlyAmounts(LocalDate from);
}
