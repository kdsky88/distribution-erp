package com.portfolio.erp.purchase;

import com.portfolio.erp.common.Checks;
import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.audit.AuditAction;
import com.portfolio.erp.common.audit.AuditService;
import com.portfolio.erp.common.audit.AuditTarget;
import com.portfolio.erp.common.error.BusinessException;
import com.portfolio.erp.common.error.ErrorCode;
import com.portfolio.erp.common.security.CurrentUser;
import com.portfolio.erp.common.sequence.DocType;
import com.portfolio.erp.common.sequence.DocumentSequenceService;
import com.portfolio.erp.item.Item;
import com.portfolio.erp.item.ItemService;
import com.portfolio.erp.partner.PartnerService;
import com.portfolio.erp.purchase.dto.PurchaseOrderRequest;
import com.portfolio.erp.purchase.dto.PurchaseOrderResponse;
import com.portfolio.erp.user.UserRepository;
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
public class PurchaseOrderService {
    private final PurchaseOrderRepository orders;
    private final PartnerService partnerService;
    private final ItemService itemService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> search(String keyword, OrderStatus status, Long supplierId,
                                                      LocalDate from, LocalDate to, Pageable pageable) {
        Specification<PurchaseOrder> spec = Specification.allOf(Specs.keyword(keyword, "orderNo", "supplier.name"),
                Specs.eq("status", status), Specs.eq("supplier.id", supplierId), Specs.dateBetween("orderDate", from, to));
        return PageResponse.of(orders.findAll(spec, pageable).map(PurchaseOrderResponse::summary));
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse get(Long id) {
        return PurchaseOrderResponse.detail(find(id));
    }

    @Transactional
    public PurchaseOrderResponse create(PurchaseOrderRequest r) {
        PurchaseOrder po = new PurchaseOrder(sequences.next(DocType.PO, r.orderDate()),
                users.getReferenceById(CurrentUser.get().id()));
        fill(po, r);
        orders.save(po);
        PurchaseOrderResponse res = PurchaseOrderResponse.detail(po);
        auditService.record(AuditAction.CREATE, AuditTarget.PURCHASE_ORDER, po.getId(), Map.of("after", res));
        return res;
    }

    /** DRAFT만, 라인 전체 교체. version 불일치 → 409 CONCURRENT_MODIFICATION (ADR-04 낙관적 락). */
    @Transactional
    public PurchaseOrderResponse update(Long id, PurchaseOrderRequest r) {
        if (r.version() == null) throw BusinessException.invalid("version은 필수입니다.");
        PurchaseOrder po = find(id);
        if (po.getVersion() != r.version()) throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
        po.getStatus().require(OrderStatus.Action.UPDATE);
        PurchaseOrderResponse before = PurchaseOrderResponse.detail(po);
        po.clearLines();
        orders.flush(); // UNIQUE(purchase_order_id, item_id): 기존 라인 DELETE를 새 라인 INSERT보다 먼저
        fill(po, r);
        orders.flush();
        PurchaseOrderResponse after = PurchaseOrderResponse.detail(po);
        auditService.record(AuditAction.UPDATE, AuditTarget.PURCHASE_ORDER, id, Map.of("before", before, "after", after));
        return after;
    }

    @Transactional
    public PurchaseOrderResponse confirm(Long id) {
        return transition(id, OrderStatus.Action.CONFIRM, AuditAction.CONFIRM);
    }

    @Transactional
    public PurchaseOrderResponse cancel(Long id) {
        return transition(id, OrderStatus.Action.CANCEL, AuditAction.CANCEL);
    }

    @Transactional
    public PurchaseOrderResponse close(Long id) {
        return transition(id, OrderStatus.Action.CLOSE, AuditAction.CLOSE);
    }

    private PurchaseOrderResponse transition(Long id, OrderStatus.Action action, AuditAction auditAction) {
        PurchaseOrder po = orders.findForUpdate(id).orElseThrow(() -> BusinessException.notFound("발주"));
        OrderStatus before = po.getStatus();
        po.transition(action);
        orders.flush(); // 응답에 증가된 version 반영
        auditService.record(auditAction, AuditTarget.PURCHASE_ORDER, id,
                Map.of("orderNo", po.getOrderNo(), "from", before, "to", po.getStatus()));
        return PurchaseOrderResponse.detail(po);
    }

    private void fill(PurchaseOrder po, PurchaseOrderRequest r) {
        List<Long> itemIds = r.lines().stream().map(PurchaseOrderRequest.Line::itemId).toList();
        Checks.requireDistinct(itemIds, "품목");
        Map<Long, Item> itemMap = itemService.findActive(itemIds);
        po.setHeader(partnerService.findActiveSupplier(r.supplierId()), r.orderDate(), r.dueDate(), r.memo());
        int lineNo = 1;
        for (PurchaseOrderRequest.Line l : r.lines()) {
            po.addLine(new PurchaseOrderLine(po, lineNo++, itemMap.get(l.itemId()), l.quantity(), l.unitPrice()));
        }
    }

    private PurchaseOrder find(Long id) {
        return orders.findById(id).orElseThrow(() -> BusinessException.notFound("발주"));
    }
}
