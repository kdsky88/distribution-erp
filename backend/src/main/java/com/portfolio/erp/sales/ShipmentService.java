package com.portfolio.erp.sales;

import com.portfolio.erp.common.Checks;
import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.common.sequence.DocType;
import com.portfolio.erp.common.sequence.DocumentSequenceService;
import com.portfolio.erp.sales.dto.ShipmentResponse;
import com.portfolio.erp.sales.dto.ShipmentRequest;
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
public class ShipmentService {
    private final ShipmentRepository shipments;
    private final SalesOrderRepository orders;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /**
     * 출고 처리 (02-process §6). 수주 행 잠금 → 상태·잔량 검증 → 전표 → 재고 행 잠금(품목ID순)·차감(+이력) → 수주 상태 갱신, 한 트랜잭션.
     * 한 라인이라도 창고 재고가 부족하면 400 INSUFFICIENT_STOCK, 전체 롤백.
     * 같은 수주에 동시 출고가 와도 수주 행 잠금으로 직렬화되어 잔량을 초과하지 않는다.
     */
    @Transactional
    public ShipmentResponse ship(Long salesOrderId, ShipmentRequest r) {
        SalesOrder so = orders.findForUpdate(salesOrderId).orElseThrow(() -> BusinessException.notFound("수주"));
        so.getStatus().require(OrderStatus.Action.PROCESS);
        Warehouse warehouse = warehouseService.findActive(r.warehouseId());
        Checks.requireDistinct(r.lines().stream().map(ShipmentRequest.Line::salesOrderLineId).toList(), "수주 라인");
        Map<Long, SalesOrderLine> soLines = so.getLines().stream()
                .collect(Collectors.toMap(SalesOrderLine::getId, Function.identity()));

        Shipment shipment = new Shipment(sequences.next(DocType.SH, r.shipmentDate()), so, warehouse,
                r.shipmentDate(), users.getReferenceById(CurrentUser.get().id()));
        for (ShipmentRequest.Line l : r.lines()) {
            SalesOrderLine soLine = soLines.get(l.salesOrderLineId());
            if (soLine == null) throw BusinessException.invalid("이 수주의 라인이 아닙니다: " + l.salesOrderLineId());
            soLine.ship(l.quantity());
            shipment.getLines().add(new ShipmentLine(shipment, soLine, l.quantity()));
        }
        so.refreshAfterShipment();
        shipments.save(shipment);
        stockService.apply(shipment.getLines().stream()
                .map(l -> new StockChange(l.getItem().getId(), warehouse.getId(), -l.getQuantity(), LedgerType.SHIPMENT))
                .toList(), RefType.SHIPMENT, shipment.getId());

        ShipmentResponse res = ShipmentResponse.from(shipment);
        auditService.record(AuditAction.CREATE, AuditTarget.SHIPMENT, shipment.getId(),
                Map.of("shipmentNo", res.shipmentNo(), "salesOrderNo", so.getOrderNo(), "warehouse", warehouse.getName(),
                        "lines", res.lines(), "orderStatus", so.getStatus()));
        return res;
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentResponse> search(Long salesOrderId, Long warehouseId, LocalDate from, LocalDate to,
                                                     Pageable pageable) {
        Specification<Shipment> spec = Specification.allOf(Specs.eq("salesOrder.id", salesOrderId),
                Specs.eq("warehouse.id", warehouseId), Specs.dateBetween("shipmentDate", from, to));
        return PageResponse.of(shipments.findAll(spec, pageable).map(ShipmentResponse::from));
    }

    @Transactional(readOnly = true)
    public ShipmentResponse get(Long id) {
        return ShipmentResponse.from(shipments.findById(id).orElseThrow(() -> BusinessException.notFound("출고 전표")));
    }
}
