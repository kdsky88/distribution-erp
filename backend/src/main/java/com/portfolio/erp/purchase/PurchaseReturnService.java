package com.portfolio.erp.purchase;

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
import com.portfolio.erp.purchase.dto.PurchaseReturnRequest;
import com.portfolio.erp.purchase.dto.PurchaseReturnResponse;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PurchaseReturnService {
    private final PurchaseReturnRepository returns;
    private final GoodsReceiptRepository receipts;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /**
     * 07 §2.2: 입고 전표 행 잠금 → 수량 검증(400 VALIDATION_ERROR) → 품목 행 잠금·가용재고 검사(RS-05)
     * → 재고 행 잠금·창고 재고 검사(apply) → 반품 전표, 재고 −(이력 PURCHASE_RETURN), 반품 누계.
     * 잠금 순서: 입고 전표 → 품목 → 재고 (07 §2.4).
     */
    @Transactional
    public PurchaseReturnResponse create(Long goodsReceiptId, PurchaseReturnRequest r) {
        GoodsReceipt receipt = receipts.findForUpdate(goodsReceiptId).orElseThrow(() -> BusinessException.notFound("입고 전표"));
        Warehouse warehouse = warehouseService.findActive(r.warehouseId() != null ? r.warehouseId() : receipt.getWarehouse().getId());
        Checks.requireDistinct(r.lines().stream().map(PurchaseReturnRequest.Line::goodsReceiptLineId).toList(), "입고 라인");
        Map<Long, GoodsReceiptLine> receiptLines = receipt.getLines().stream()
                .collect(Collectors.toMap(GoodsReceiptLine::getId, Function.identity()));

        // 반품 누계 증가 = 수량 검증. 이후 단계가 실패하면 트랜잭션과 함께 롤백된다.
        Map<GoodsReceiptLine, Integer> targets = new LinkedHashMap<>();
        for (PurchaseReturnRequest.Line l : r.lines()) {
            GoodsReceiptLine line = receiptLines.get(l.goodsReceiptLineId());
            if (line == null) throw BusinessException.invalid("이 입고 전표의 라인이 아닙니다: " + l.goodsReceiptLineId());
            line.addReturned(l.quantity());
            targets.put(line, l.quantity());
        }
        stockService.requireAvailable(targets.entrySet().stream().collect(
                Collectors.toMap(e -> e.getKey().getItem().getId(), Map.Entry::getValue, Integer::sum)));

        PurchaseReturn ret = new PurchaseReturn(sequences.next(DocType.PR, r.returnDate()), receipt, warehouse, r.returnDate(),
                r.reason().trim(), users.getReferenceById(CurrentUser.get().id()));
        targets.forEach((line, qty) -> ret.getLines().add(new PurchaseReturnLine(ret, line, qty)));
        returns.save(ret);
        stockService.apply(ret.getLines().stream()
                .map(l -> new StockChange(l.getItem().getId(), warehouse.getId(), -l.getQuantity(), LedgerType.PURCHASE_RETURN))
                .toList(), RefType.PURCHASE_RETURN, ret.getId());

        PurchaseReturnResponse res = PurchaseReturnResponse.from(ret);
        auditService.record(AuditAction.CREATE, AuditTarget.PURCHASE_RETURN, ret.getId(),
                Map.of("returnNo", res.returnNo(), "goodsReceiptNo", res.goodsReceiptNo(), "warehouse", warehouse.getName(),
                        "reason", res.reason(), "lines", res.lines()));
        return res;
    }

    /** keyword: 반품번호/입고번호/공급사명, from/to: returnDate. */
    @Transactional(readOnly = true)
    public PageResponse<PurchaseReturnResponse> search(String keyword, Long supplierId, Long warehouseId, LocalDate from,
                                                       LocalDate to, Pageable pageable) {
        Specification<PurchaseReturn> spec = Specification.allOf(
                Specs.keyword(keyword, "returnNo", "goodsReceipt.receiptNo", "goodsReceipt.purchaseOrder.supplier.name"),
                Specs.eq("goodsReceipt.purchaseOrder.supplier.id", supplierId), Specs.eq("warehouse.id", warehouseId),
                Specs.dateBetween("returnDate", from, to));
        return PageResponse.of(returns.findAll(spec, pageable).map(PurchaseReturnResponse::from));
    }

    @Transactional(readOnly = true)
    public PurchaseReturnResponse get(Long id) {
        return PurchaseReturnResponse.from(returns.findById(id).orElseThrow(() -> BusinessException.notFound("구매 반품")));
    }
}
