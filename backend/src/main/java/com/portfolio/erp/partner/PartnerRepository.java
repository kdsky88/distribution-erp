package com.portfolio.erp.partner;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PartnerRepository extends JpaRepository<Partner, Long> {

    @Query("""
            select p from Partner p
            where (:type is null or p.type = :type)
              and (lower(p.name) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(p.businessNo, '')) like lower(concat('%', :keyword, '%')))
            """)
    Page<Partner> search(String keyword, Partner.Type type, Pageable pageable);
}
