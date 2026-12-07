package com.portfolio.erp.warehouse;

import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.warehouse.dto.WarehouseRequest;
import com.portfolio.erp.warehouse.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WarehouseService {
    private final WarehouseRepository warehouses;
    private final AuditService auditService;

    /** 창고는 소수라 페이지네이션 없이 배열 (04 §3). */
    @Transactional(readOnly = true)
    public List<WarehouseResponse> list(Boolean active) {
        Sort sort = Sort.by("id");
        List<Warehouse> list = active == null ? warehouses.findAll(sort) : warehouses.findByActive(active, sort);
        return list.stream().map(WarehouseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public WarehouseResponse get(Long id) {
        return WarehouseResponse.from(find(id));
    }

    @Transactional
    public WarehouseResponse create(WarehouseRequest r) {
        if (warehouses.existsByCode(r.code().trim())) {
            throw new BusinessException(ErrorCode.DUPLICATE, "이미 사용 중인 창고코드입니다: " + r.code());
        }
        Warehouse w = warehouses.save(new Warehouse(r));
        WarehouseResponse res = WarehouseResponse.from(w);
        auditService.record(AuditAction.CREATE, AuditTarget.WAREHOUSE, w.getId(), Map.of("after", res));
        return res;
    }

    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest r) {
        Warehouse w = find(id);
        WarehouseResponse before = WarehouseResponse.from(w);
        w.update(r);
        WarehouseResponse after = WarehouseResponse.from(w);
        auditService.record(before.active() && !after.active() ? AuditAction.DEACTIVATE : AuditAction.UPDATE,
                AuditTarget.WAREHOUSE, id, Map.of("before", before, "after", after));
        return after;
    }

    public Warehouse find(Long id) {
        return warehouses.findById(id).orElseThrow(() -> BusinessException.notFound("창고"));
    }

    public Warehouse findActive(Long id) {
        Warehouse w = find(id);
        if (!w.isActive()) throw BusinessException.invalid("비활성 창고는 선택할 수 없습니다: " + w.getName());
        return w;
    }
}
