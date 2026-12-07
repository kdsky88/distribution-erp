package com.portfolio.erp.sales;

import com.portfolio.erp.common.Checks;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.common.sequence.DocType;
import com.portfolio.erp.common.sequence.DocumentSequenceService;
import com.portfolio.erp.sales.dto.SalesReturnRequest;
import com.portfolio.erp.sales.dto.SalesReturnResponse;
import com.portfolio.erp.stock.LedgerType;
import com.portfolio.erp.stock.RefType;
import com.portfolio.erp.stock.StockChange;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.user.UserRepository;
import com.portfolio.erp.warehouse.Warehouse;
import com.portfolio.erp.warehouse.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalesReturnService {
    private final SalesReturnRepository returns;
    private final ShipmentRepository shipments;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /**
     * 07 §2.1: 출고 전표 행 잠금 → 라인별 반품 가능(출고 − 기반품) 검증 → 반품 전표 → 재고 +(이력 SALES_RETURN) → 반품 누계.
     * 재고 증가라 가용재고가 줄지 않으므로 품목 잠금은 하지 않는다 (07 §2.4).
     */
    @Transactional
    public SalesReturnResponse create(Long shipmentId, SalesReturnRequest r) {
        Shipment shipment = shipments.findForUpdate(shipmentId).orElseThrow(() -> BusinessException.notFound("출고 전표"));
        Warehouse warehouse = warehouseService.findActive(r.warehouseId() != null ? r.warehouseId() : shipment.getWarehouse().getId());
        Checks.requireDistinct(r.lines().stream().map(SalesReturnRequest.Line::shipmentLineId).toList(), "출고 라인");
        Map<Long, ShipmentLine> shipmentLines = shipment.getLines().stream()
                .collect(Collectors.toMap(ShipmentLine::getId, Function.identity()));

        SalesReturn ret = new SalesReturn(sequences.next(DocType.SR, r.returnDate()), shipment, warehouse, r.returnDate(),
                r.reason().trim(), users.getReferenceById(CurrentUser.get().id()));
        for (SalesReturnRequest.Line l : r.lines()) {
            ShipmentLine line = shipmentLines.get(l.shipmentLineId());
            if (line == null) throw BusinessException.invalid("이 출고 전표의 라인이 아닙니다: " + l.shipmentLineId());
            line.addReturned(l.quantity());
            ret.getLines().add(new SalesReturnLine(ret, line, l.quantity()));
        }
        returns.save(ret);
        stockService.apply(ret.getLines().stream()
                .map(l -> new StockChange(l.getItem().getId(), warehouse.getId(), l.getQuantity(), LedgerType.SALES_RETURN))
                .toList(), RefType.SALES_RETURN, ret.getId());

        SalesReturnResponse res = SalesReturnResponse.from(ret);
        auditService.record(AuditAction.CREATE, AuditTarget.SALES_RETURN, ret.getId(),
                Map.of("returnNo", res.returnNo(), "shipmentNo", res.shipmentNo(), "warehouse", warehouse.getName(),
                        "reason", res.reason(), "lines", res.lines()));
        return res;
    }

    /** keyword: 반품번호/출고번호/고객명, from/to: returnDate. */
    @Transactional(readOnly = true)
    public PageResponse<SalesReturnResponse> search(String keyword, Long customerId, Long warehouseId, LocalDate from,
                                                    LocalDate to, Pageable pageable) {
        Specification<SalesReturn> spec = Specification.allOf(
                Specs.keyword(keyword, "returnNo", "shipment.shipmentNo", "shipment.salesOrder.customer.name"),
                Specs.eq("shipment.salesOrder.customer.id", customerId), Specs.eq("warehouse.id", warehouseId),
                Specs.dateBetween("returnDate", from, to));
        return PageResponse.of(returns.findAll(spec, pageable).map(SalesReturnResponse::from));
    }

    @Transactional(readOnly = true)
    public SalesReturnResponse get(Long id) {
        return SalesReturnResponse.from(returns.findById(id).orElseThrow(() -> BusinessException.notFound("판매 반품")));
    }
}
