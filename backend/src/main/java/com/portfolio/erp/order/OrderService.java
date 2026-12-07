package com.portfolio.erp.order;

import com.portfolio.erp.common.ApiException;
import com.portfolio.erp.common.PageResponse;
import com.portfolio.erp.item.ItemService;
import com.portfolio.erp.partner.PartnerService;
import com.portfolio.erp.stock.StockMovement;
import com.portfolio.erp.stock.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;

@Service
@Transactional
@RequiredArgsConstructor
public class OrderService {
    private final SalesOrderRepository orders;
    private final PartnerService partnerService;
    private final ItemService itemService;
    private final StockService stockService;

    @Transactional(readOnly = true)
    public PageResponse<OrderDto.Response> list(String keyword, SalesOrder.Status status, Pageable pageable) {
        return PageResponse.of(orders.search(keyword, status, pageable).map(OrderDto.Response::from));
    }

    @Transactional(readOnly = true)
    public OrderDto.Response get(Long id) {
        return OrderDto.Response.from(find(id));
    }

    public OrderDto.Response create(OrderDto.Request r) {
        // ponytail: count 기반 채번. 동시 생성 시 unique 제약 위반 가능 → 트래픽 생기면 시퀀스 테이블로
        String prefix = "SO-" + r.orderDate().format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        String orderNo = prefix + "%04d".formatted(orders.countByOrderNoStartingWith(prefix) + 1);
        SalesOrder order = new SalesOrder(orderNo, partnerService.find(r.partnerId()), r.orderDate());
        r.lines().forEach(l -> order.addLine(
                new OrderLine(order, itemService.find(l.itemId()), l.quantity(), l.unitPrice())));
        return OrderDto.Response.from(orders.save(order));
    }

    public OrderDto.Response confirm(Long id) {
        SalesOrder order = find(id);
        order.moveTo(SalesOrder.Status.CONFIRMED);
        return OrderDto.Response.from(order);
    }

    /** CONFIRMED → SHIPPED. 라인별 OUT 재고이동 생성, 하나라도 부족하면 전체 롤백(400). */
    public OrderDto.Response ship(Long id, String username) {
        SalesOrder order = find(id);
        order.moveTo(SalesOrder.Status.SHIPPED);
        order.getLines().forEach(l -> stockService.record(l.getItem().getId(), StockMovement.Type.OUT,
                l.getQuantity(), order.getOrderNo() + " 출고", username));
        return OrderDto.Response.from(order);
    }

    public OrderDto.Response cancel(Long id) {
        SalesOrder order = find(id);
        order.moveTo(SalesOrder.Status.CANCELLED);
        return OrderDto.Response.from(order);
    }

    private SalesOrder find(Long id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("주문"));
    }
}
