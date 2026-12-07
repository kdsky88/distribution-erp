package com.portfolio.erp.stock.transfer;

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
import com.portfolio.erp.stock.transfer.dto.StockTransferResponse;
import com.portfolio.erp.stock.transfer.dto.TransferRequest;
import com.portfolio.erp.user.UserRepository;
import com.portfolio.erp.warehouse.Warehouse;
import com.portfolio.erp.warehouse.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class StockTransferService {
    private final StockTransferRepository transfers;
    private final WarehouseService warehouseService;
    private final ItemService itemService;
    private final StockService stockService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    /** 출발 차감 + 도착 증가 + 이력 2건이 한 트랜잭션. 품목 합계 재고는 불변. */
    @Transactional
    public StockTransferResponse create(TransferRequest r) {
        if (Objects.equals(r.fromWarehouseId(), r.toWarehouseId())) {
            throw BusinessException.invalid("출발 창고와 도착 창고가 같을 수 없습니다.");
        }
        Warehouse from = warehouseService.findActive(r.fromWarehouseId());
        Warehouse to = warehouseService.findActive(r.toWarehouseId());
        List<Long> itemIds = r.lines().stream().map(TransferRequest.Line::itemId).toList();
        Checks.requireDistinct(itemIds, "품목");
        Map<Long, Item> itemMap = itemService.findActive(itemIds);

        StockTransfer transfer = new StockTransfer(sequences.next(DocType.TR, r.transferDate()), from, to,
                r.transferDate(), r.memo(), users.getReferenceById(CurrentUser.get().id()));
        List<StockChange> changes = new ArrayList<>();
        for (TransferRequest.Line l : r.lines()) {
            transfer.getLines().add(new StockTransferLine(transfer, itemMap.get(l.itemId()), l.quantity()));
            changes.add(new StockChange(l.itemId(), from.getId(), -l.quantity(), LedgerType.TRANSFER_OUT));
            changes.add(new StockChange(l.itemId(), to.getId(), l.quantity(), LedgerType.TRANSFER_IN));
        }
        transfers.save(transfer);
        stockService.apply(changes, RefType.STOCK_TRANSFER, transfer.getId());

        StockTransferResponse res = StockTransferResponse.from(transfer);
        auditService.record(AuditAction.CREATE, AuditTarget.STOCK_TRANSFER, transfer.getId(),
                Map.of("transferNo", res.transferNo(), "from", from.getName(), "to", to.getName(), "lines", res.lines()));
        return res;
    }

    /** warehouseId: 출발 또는 도착. */
    @Transactional(readOnly = true)
    public PageResponse<StockTransferResponse> search(Long warehouseId, LocalDate from, LocalDate to, Pageable pageable) {
        Specification<StockTransfer> eitherWarehouse = warehouseId == null ? null : (root, q, cb) -> cb.or(
                cb.equal(root.get("fromWarehouse").get("id"), warehouseId),
                cb.equal(root.get("toWarehouse").get("id"), warehouseId));
        Specification<StockTransfer> spec = Specification.allOf(eitherWarehouse, Specs.dateBetween("transferDate", from, to));
        return PageResponse.of(transfers.findAll(spec, pageable).map(StockTransferResponse::from));
    }

    @Transactional(readOnly = true)
    public StockTransferResponse get(Long id) {
        return StockTransferResponse.from(transfers.findById(id).orElseThrow(() -> BusinessException.notFound("창고 이동")));
    }
}
