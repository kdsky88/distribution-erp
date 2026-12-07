package com.portfolio.erp.purchase;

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
import com.portfolio.erp.purchase.dto.GoodsReceiptResponse;
import com.portfolio.erp.purchase.dto.ReceiptRequest;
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
public class GoodsReceiptService {
    private final GoodsReceiptRepository receipts;
    private final PurchaseOrderRepository orders;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /**
     * 입고 처리 (02-process §5). 발주 행 잠금 → 상태·잔량 검증 → 전표 → 재고(+이력) → 발주 상태 갱신, 한 트랜잭션.
     * 같은 발주에 동시 입고가 와도 발주 행 잠금으로 직렬화되어 잔량을 초과하지 않는다.
     */
    @Transactional
    public GoodsReceiptResponse receive(Long purchaseOrderId, ReceiptRequest r) {
        PurchaseOrder po = orders.findForUpdate(purchaseOrderId).orElseThrow(() -> BusinessException.notFound("발주"));
        po.getStatus().require(OrderStatus.Action.PROCESS);
        Warehouse warehouse = warehouseService.findActive(r.warehouseId());
        Checks.requireDistinct(r.lines().stream().map(ReceiptRequest.Line::purchaseOrderLineId).toList(), "발주 라인");
        Map<Long, PurchaseOrderLine> poLines = po.getLines().stream()
                .collect(Collectors.toMap(PurchaseOrderLine::getId, Function.identity()));

        GoodsReceipt receipt = new GoodsReceipt(sequences.next(DocType.GR, r.receiptDate()), po, warehouse,
                r.receiptDate(), users.getReferenceById(CurrentUser.get().id()));
        for (ReceiptRequest.Line l : r.lines()) {
            PurchaseOrderLine poLine = poLines.get(l.purchaseOrderLineId());
            if (poLine == null) throw BusinessException.invalid("이 발주의 라인이 아닙니다: " + l.purchaseOrderLineId());
            poLine.receive(l.quantity());
            receipt.getLines().add(new GoodsReceiptLine(receipt, poLine, l.quantity()));
        }
        po.refreshAfterReceipt();
        receipts.save(receipt);
        stockService.apply(receipt.getLines().stream()
                .map(l -> new StockChange(l.getItem().getId(), warehouse.getId(), l.getQuantity(), LedgerType.RECEIPT))
                .toList(), RefType.GOODS_RECEIPT, receipt.getId());

        GoodsReceiptResponse res = GoodsReceiptResponse.from(receipt);
        auditService.record(AuditAction.CREATE, AuditTarget.GOODS_RECEIPT, receipt.getId(),
                Map.of("receiptNo", res.receiptNo(), "purchaseOrderNo", po.getOrderNo(), "warehouse", warehouse.getName(),
                        "lines", res.lines(), "orderStatus", po.getStatus()));
        return res;
    }

    @Transactional(readOnly = true)
    public PageResponse<GoodsReceiptResponse> search(Long purchaseOrderId, Long warehouseId, LocalDate from, LocalDate to,
                                                     Pageable pageable) {
        Specification<GoodsReceipt> spec = Specification.allOf(Specs.eq("purchaseOrder.id", purchaseOrderId),
                Specs.eq("warehouse.id", warehouseId), Specs.dateBetween("receiptDate", from, to));
        return PageResponse.of(receipts.findAll(spec, pageable).map(GoodsReceiptResponse::from));
    }

    @Transactional(readOnly = true)
    public GoodsReceiptResponse get(Long id) {
        return GoodsReceiptResponse.from(receipts.findById(id).orElseThrow(() -> BusinessException.notFound("입고 전표")));
    }
}
