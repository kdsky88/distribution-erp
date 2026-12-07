package com.portfolio.erp.stock.adjustment;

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
import com.portfolio.erp.item.Item;
import com.portfolio.erp.item.ItemService;
import com.portfolio.erp.stock.LedgerType;
import com.portfolio.erp.stock.RefType;
import com.portfolio.erp.stock.StockChange;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.stock.adjustment.dto.AdjustmentRequest;
import com.portfolio.erp.stock.adjustment.dto.StockAdjustmentResponse;
import com.portfolio.erp.user.UserRepository;
import com.portfolio.erp.warehouse.Warehouse;
import com.portfolio.erp.warehouse.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StockAdjustmentService {
    private final StockAdjustmentRepository adjustments;
    private final WarehouseService warehouseService;
    private final ItemService itemService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /** 서버가 잠근 현재 재고로 difference = 실사 − 현재 를 계산. difference 0인 라인이 있으면 400. */
    @Transactional
    public StockAdjustmentResponse create(AdjustmentRequest r) {
        Warehouse warehouse = warehouseService.findActive(r.warehouseId());
        List<Long> itemIds = r.lines().stream().map(AdjustmentRequest.Line::itemId).toList();
        Checks.requireDistinct(itemIds, "품목");
        Map<Long, Item> itemMap = itemService.findActive(itemIds);
        Map<Long, Integer> current = stockService.lockQuantities(warehouse.getId(), itemIds);

        // 조정은 업무일자가 없어 처리일(오늘) 기준 채번
        StockAdjustment adj = new StockAdjustment(sequences.next(DocType.AJ, LocalDate.now(Specs.SEOUL)), warehouse,
                r.reason().trim(), users.getReferenceById(CurrentUser.get().id()));
        for (AdjustmentRequest.Line l : r.lines()) {
            int system = current.get(l.itemId());
            if (system == l.countedQuantity()) {
                throw BusinessException.invalid("실사 수량이 현재 재고와 같습니다: %s (%d)".formatted(itemMap.get(l.itemId()).getName(), system));
            }
            adj.getLines().add(new StockAdjustmentLine(adj, itemMap.get(l.itemId()), system, l.countedQuantity()));
        }
        adjustments.save(adj);
        stockService.apply(adj.getLines().stream()
                .map(l -> new StockChange(l.getItem().getId(), warehouse.getId(), l.getDifference(), LedgerType.ADJUSTMENT))
                .toList(), RefType.STOCK_ADJUSTMENT, adj.getId());

        StockAdjustmentResponse res = StockAdjustmentResponse.from(adj);
        auditService.record(AuditAction.CREATE, AuditTarget.STOCK_ADJUSTMENT, adj.getId(),
                Map.of("adjustmentNo", res.adjustmentNo(), "warehouse", warehouse.getName(), "reason", res.reason(),
                        "lines", res.lines()));
        return res;
    }

    /** 조정은 업무일자가 없어 from/to를 처리일(createdAt, 서울) 기준으로 거른다. */
    @Transactional(readOnly = true)
    public PageResponse<StockAdjustmentResponse> search(Long warehouseId, LocalDate from, LocalDate to, Pageable pageable) {
        Specification<StockAdjustment> spec = Specification.allOf(Specs.eq("warehouse.id", warehouseId),
                Specs.createdBetween(from, to));
        return PageResponse.of(adjustments.findAll(spec, pageable).map(StockAdjustmentResponse::from));
    }

    @Transactional(readOnly = true)
    public StockAdjustmentResponse get(Long id) {
        return StockAdjustmentResponse.from(adjustments.findById(id).orElseThrow(() -> BusinessException.notFound("재고 조정")));
    }
}
