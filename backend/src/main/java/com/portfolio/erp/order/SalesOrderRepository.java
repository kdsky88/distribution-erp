package com.portfolio.erp.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

    @Query(value = """
            select o from SalesOrder o join fetch o.partner p
            where (:status is null or o.status = :status)
              and (lower(o.orderNo) like lower(concat('%', :keyword, '%'))
                   or lower(p.name) like lower(concat('%', :keyword, '%')))
            """,
            countQuery = """
            select count(o) from SalesOrder o join o.partner p
            where (:status is null or o.status = :status)
              and (lower(o.orderNo) like lower(concat('%', :keyword, '%'))
                   or lower(p.name) like lower(concat('%', :keyword, '%')))
            """)
    Page<SalesOrder> search(String keyword, SalesOrder.Status status, Pageable pageable);

    long countByOrderNoStartingWith(String prefix);

    long countByStatus(SalesOrder.Status status);

    boolean existsByPartnerId(Long partnerId);

    @Query("select count(l) > 0 from OrderLine l where l.item.id = :itemId")
    boolean existsLineByItemId(Long itemId);

    List<SalesOrder> findByStatusAndOrderDateGreaterThanEqual(SalesOrder.Status status, LocalDate from);
}
