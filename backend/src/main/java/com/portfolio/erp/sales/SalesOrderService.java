package com.portfolio.erp.sales;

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
import com.portfolio.erp.sales.dto.SalesOrderRequest;
import com.portfolio.erp.sales.dto.SalesOrderResponse;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalesOrderService {
    private final SalesOrderRepository orders;
    private final PartnerService partnerService;
    private final ItemService itemService;
    private final DocumentSequenceService sequences;
    private final AuditService auditService;
    private final UserRepository users;
    private final StockService stockService;

    @Transactional(readOnly = true)
    public PageResponse<SalesOrderResponse> search(String keyword, OrderStatus status, Long customerId,
                                                      LocalDate from, LocalDate to, Pageable pageable) {
        Specification<SalesOrder> spec = Specification.allOf(Specs.keyword(keyword, "orderNo", "customer.name"),
                Specs.eq("status", status), Specs.eq("customer.id", customerId), Specs.dateBetween("orderDate", from, to));
        return PageResponse.of(orders.findAll(spec, pageable).map(SalesOrderResponse::summary));
    }

    @Transactional(readOnly = true)
    public SalesOrderResponse get(Long id) {
        return SalesOrderResponse.detail(find(id));
    }

    @Transactional
    public SalesOrderResponse create(SalesOrderRequest r) {
        SalesOrder so = new SalesOrder(sequences.next(DocType.SO, r.orderDate()),
                users.getReferenceById(CurrentUser.get().id()));
        fill(so, r);
        orders.save(so);
        SalesOrderResponse res = SalesOrderResponse.detail(so);
        auditService.record(AuditAction.CREATE, AuditTarget.SALES_ORDER, so.getId(), Map.of("after", res));
        return res;
    }

    /** DRAFT만, 라인 전체 교체. version 불일치 → 409 CONCURRENT_MODIFICATION (ADR-04 낙관적 락). */
    @Transactional
    public SalesOrderResponse update(Long id, SalesOrderRequest r) {
        if (r.version() == null) throw BusinessException.invalid("version은 필수입니다.");
        SalesOrder so = find(id);
        if (so.getVersion() != r.version()) throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
        so.getStatus().require(OrderStatus.Action.UPDATE);
        SalesOrderResponse before = SalesOrderResponse.detail(so);
        so.clearLines();
        orders.flush(); // UNIQUE(sales_order_id, item_id): 기존 라인 DELETE를 새 라인 INSERT보다 먼저
        fill(so, r);
        orders.flush();
        SalesOrderResponse after = SalesOrderResponse.detail(so);
        auditService.record(AuditAction.UPDATE, AuditTarget.SALES_ORDER, id, Map.of("before", before, "after", after));
        return after;
    }

    @Transactional
    public SalesOrderResponse confirm(Long id) {
        return transition(id, OrderStatus.Action.CONFIRM, AuditAction.CONFIRM);
    }

    @Transactional
    public SalesOrderResponse cancel(Long id) {
        return transition(id, OrderStatus.Action.CANCEL, AuditAction.CANCEL);
    }

    @Transactional
    public SalesOrderResponse close(Long id) {
        return transition(id, OrderStatus.Action.CLOSE, AuditAction.CLOSE);
    }

    private SalesOrderResponse transition(Long id, OrderStatus.Action action, AuditAction auditAction) {
        SalesOrder so = orders.findForUpdate(id).orElseThrow(() -> BusinessException.notFound("수주"));
        OrderStatus before = so.getStatus();
        if (action == OrderStatus.Action.CONFIRM) {
            // 07 RS-03: 상태 확인(409) 후 품목 행 잠금 → 라인마다 수량 ≤ 가용재고 (잠금 순서: 수주 → 품목)
            before.require(action);
            stockService.requireAvailable(so.getLines().stream().collect(
                    Collectors.toMap(l -> l.getItem().getId(), SalesOrderLine::getQuantity, Integer::sum)));
        }
        so.transition(action);
        orders.flush(); // 응답에 증가된 version 반영
        auditService.record(auditAction, AuditTarget.SALES_ORDER, id,
                Map.of("orderNo", so.getOrderNo(), "from", before, "to", so.getStatus()));
        return SalesOrderResponse.detail(so);
    }

    private void fill(SalesOrder so, SalesOrderRequest r) {
        List<Long> itemIds = r.lines().stream().map(SalesOrderRequest.Line::itemId).toList();
        Checks.requireDistinct(itemIds, "품목");
        Map<Long, Item> itemMap = itemService.findActive(itemIds);
        so.setHeader(partnerService.findActiveCustomer(r.customerId()), r.orderDate(), r.dueDate(), r.memo());
        int lineNo = 1;
        for (SalesOrderRequest.Line l : r.lines()) {
            so.addLine(new SalesOrderLine(so, lineNo++, itemMap.get(l.itemId()), l.quantity(), l.unitPrice()));
        }
    }

    private SalesOrder find(Long id) {
        return orders.findById(id).orElseThrow(() -> BusinessException.notFound("수주"));
    }
}
