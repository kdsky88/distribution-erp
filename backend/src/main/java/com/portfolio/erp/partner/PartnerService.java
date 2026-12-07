package com.portfolio.erp.partner;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.order.SalesOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class PartnerService {
    private final PartnerRepository partners;
    private final SalesOrderRepository orders;

    @Transactional(readOnly = true)
    public PageResponse<PartnerDto.Response> list(String keyword, Partner.Type type, Pageable pageable) {
        return PageResponse.of(partners.search(keyword, type, pageable).map(PartnerDto.Response::from));
    }

    @Transactional(readOnly = true)
    public PartnerDto.Response get(Long id) {
        return PartnerDto.Response.from(find(id));
    }

    public PartnerDto.Response create(PartnerDto.Request r) {
        return PartnerDto.Response.from(partners.save(new Partner(r)));
    }

    public PartnerDto.Response update(Long id, PartnerDto.Request r) {
        Partner p = find(id);
        p.update(r);
        return PartnerDto.Response.from(p);
    }

    public void delete(Long id) {
        Partner p = find(id);
        if (orders.existsByPartnerId(id)) throw ApiException.conflict("주문 이력이 있는 거래처는 삭제할 수 없습니다.");
        partners.delete(p);
    }

    public Partner find(Long id) {
        return partners.findById(id).orElseThrow(() -> ApiException.notFound("거래처"));
    }
}
