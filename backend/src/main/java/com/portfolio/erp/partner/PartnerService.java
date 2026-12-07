package com.portfolio.erp.partner;

import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.partner.dto.PartnerRequest;
import com.portfolio.erp.partner.dto.PartnerResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PartnerService {
    private final PartnerRepository partners;
    private final AuditService auditService;

    /** type=SUPPLIER → SUPPLIER+BOTH, type=CUSTOMER → CUSTOMER+BOTH (선택 목록용), BOTH → BOTH만. */
    @Transactional(readOnly = true)
    public PageResponse<PartnerResponse> search(String keyword, PartnerType type, Boolean active, Pageable pageable) {
        List<PartnerType> types = type == null ? null : type == PartnerType.BOTH ? List.of(PartnerType.BOTH)
                : List.of(type, PartnerType.BOTH);
        Specification<Partner> spec = Specification.allOf(
                Specs.keyword(keyword, "name", "businessNo"), Specs.in("type", types), Specs.eq("active", active));
        return PageResponse.of(partners.findAll(spec, pageable).map(PartnerResponse::from));
    }

    @Transactional(readOnly = true)
    public PartnerResponse get(Long id) {
        return PartnerResponse.from(find(id));
    }

    @Transactional
    public PartnerResponse create(PartnerRequest r) {
        if (partners.existsByBusinessNo(r.businessNo().trim())) throw duplicate(r.businessNo());
        Partner p = partners.save(new Partner(r));
        PartnerResponse res = PartnerResponse.from(p);
        auditService.record(AuditAction.CREATE, AuditTarget.PARTNER, p.getId(), Map.of("after", res));
        return res;
    }

    @Transactional
    public PartnerResponse update(Long id, PartnerRequest r) {
        Partner p = find(id);
        if (partners.existsByBusinessNoAndIdNot(r.businessNo().trim(), id)) throw duplicate(r.businessNo());
        PartnerResponse before = PartnerResponse.from(p);
        p.update(r);
        PartnerResponse after = PartnerResponse.from(p);
        auditService.record(before.active() && !after.active() ? AuditAction.DEACTIVATE : AuditAction.UPDATE,
                AuditTarget.PARTNER, id, Map.of("before", before, "after", after));
        return after;
    }

    public Partner find(Long id) {
        return partners.findById(id).orElseThrow(() -> BusinessException.notFound("거래처"));
    }

    /** 발주 공급사: SUPPLIER/BOTH + active. */
    public Partner findActiveSupplier(Long id) {
        Partner p = findActive(id);
        if (!p.getType().canSupply()) throw BusinessException.invalid("공급사(SUPPLIER/BOTH)가 아닙니다: " + p.getName());
        return p;
    }

    /** 수주 고객: CUSTOMER/BOTH + active. */
    public Partner findActiveCustomer(Long id) {
        Partner p = findActive(id);
        if (!p.getType().canBuy()) throw BusinessException.invalid("고객(CUSTOMER/BOTH)이 아닙니다: " + p.getName());
        return p;
    }

    private Partner findActive(Long id) {
        Partner p = find(id);
        if (!p.isActive()) throw BusinessException.invalid("비활성 거래처는 선택할 수 없습니다: " + p.getName());
        return p;
    }

    private static BusinessException duplicate(String businessNo) {
        return new BusinessException(ErrorCode.DUPLICATE, "이미 등록된 사업자번호입니다: " + businessNo);
    }
}
