package com.portfolio.erp.purchase;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface PurchaseReturnRepository extends JpaRepository<PurchaseReturn, Long>, JpaSpecificationExecutor<PurchaseReturn> {

    /** 월별 구매반품 금액 = 반품수량 × 원 발주 라인 단가, 반품일 기준 (07 §5.3). [month "yyyy-MM", amount] */
    @Query(value = """
            SELECT to_char(pr.return_date, 'YYYY-MM') AS month, SUM(prl.quantity * pol.unit_price) AS amount
            FROM purchase_return_lines prl
            JOIN purchase_returns pr ON pr.id = prl.purchase_return_id
            JOIN goods_receipt_lines grl ON grl.id = prl.goods_receipt_line_id
            JOIN purchase_order_lines pol ON pol.id = grl.purchase_order_line_id
            WHERE pr.return_date >= :from
            GROUP BY 1""", nativeQuery = true)
    List<Object[]> monthlyAmounts(LocalDate from);
}
