package com.portfolio.erp.item;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface ItemRepository extends JpaRepository<Item, Long>, JpaSpecificationExecutor<Item> {
    boolean existsByCode(String code);

    long countByActiveTrue();

    /**
     * ADR-19: 예약은 계산값이라 잠글 행이 없으므로 품목 행을 품목 단위 잠금 대상으로 쓴다. 품목ID 순.
     * PESSIMISTIC_WRITE는 Hibernate 6.6(PostgreSQL)에서 FOR NO KEY UPDATE로 나간다(테스트 SQL 로그로 확인). 이동·조정·반품이
     * 재고 행 잠금 후 INSERT하며 거는 items FK 검사(FOR KEY SHARE)와 충돌하지 않으므로 품목→재고 순 잠금과 교착이 생기지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Item i where i.id in :ids order by i.id")
    List<Item> lockAll(Collection<Long> ids);
}
