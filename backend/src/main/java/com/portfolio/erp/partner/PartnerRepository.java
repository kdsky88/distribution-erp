package com.portfolio.erp.partner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PartnerRepository extends JpaRepository<Partner, Long>, JpaSpecificationExecutor<Partner> {
    boolean existsByBusinessNo(String businessNo);

    boolean existsByBusinessNoAndIdNot(String businessNo, Long id);

    long countByActiveTrue();
}
