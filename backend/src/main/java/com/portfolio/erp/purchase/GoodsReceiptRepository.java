package com.portfolio.erp.purchase;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, Long>, JpaSpecificationExecutor<GoodsReceipt> {

    /** 월별 매입 = 입고 수량 × 발주 라인 단가 (04 §9). [month "yyyy-MM", amount] */
    @Query(value = """
            SELECT to_char(gr.receipt_date, 'YYYY-MM') AS month, SUM(grl.quantity * pol.unit_price) AS amount
            FROM goods_receipt_lines grl
            JOIN goods_receipts gr ON gr.id = grl.goods_receipt_id
            JOIN purchase_order_lines pol ON pol.id = grl.purchase_order_line_id
            WHERE gr.receipt_date >= :from
            GROUP BY 1""", nativeQuery = true)
    List<Object[]> monthlyAmounts(LocalDate from);

    /** ADR-20: 반품은 원 전표 행을 먼저 잠가 같은 전표의 동시 반품을 직렬화한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select x from GoodsReceipt x where x.id = :id")
    Optional<GoodsReceipt> findForUpdate(Long id);
}
