package com.portfolio.erp.dashboard;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.dashboard.dto.DashboardSummary;
import com.portfolio.erp.item.ItemRepository;
import com.portfolio.erp.partner.PartnerRepository;
import com.portfolio.erp.purchase.GoodsReceiptRepository;
import com.portfolio.erp.purchase.PurchaseOrderRepository;
import com.portfolio.erp.sales.SalesOrderRepository;
import com.portfolio.erp.sales.ShipmentRepository;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.warehouse.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private static final List<OrderStatus> OPEN = List.of(OrderStatus.CONFIRMED, OrderStatus.PARTIAL);

    private final ItemRepository items;
    private final PartnerRepository partners;
    private final WarehouseRepository warehouses;
    private final PurchaseOrderRepository purchaseOrders;
    private final SalesOrderRepository salesOrders;
    private final GoodsReceiptRepository receipts;
    private final ShipmentRepository shipments;
    private final StockService stockService;

    /** 기준정보 수는 활성 건수. 월별 금액은 주문 금액이 아니라 실제 입고·출고 기준 (04 §9), 서울 기준 이번 달 포함 6개월. */
    @Transactional(readOnly = true)
    public DashboardSummary summary() {
        YearMonth thisMonth = YearMonth.now(Specs.SEOUL);
        LocalDate from = thisMonth.minusMonths(5).atDay(1);
        Map<String, Long> purchase = toMap(receipts.monthlyAmounts(from));
        Map<String, Long> sales = toMap(shipments.monthlyAmounts(from));
        List<DashboardSummary.Monthly> monthly = IntStream.rangeClosed(0, 5)
                .mapToObj(i -> thisMonth.minusMonths(5 - i).toString())
                .map(m -> new DashboardSummary.Monthly(m, purchase.getOrDefault(m, 0L), sales.getOrDefault(m, 0L)))
                .toList();
        return new DashboardSummary(items.countByActiveTrue(), partners.countByActiveTrue(), warehouses.countByActiveTrue(),
                purchaseOrders.countByStatusIn(OPEN), salesOrders.countByStatusIn(OPEN),
                stockService.search(null, null, true, PageRequest.of(0, 10)).content(), monthly);
    }

    private static Map<String, Long> toMap(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(r -> (String) r[0], r -> ((Number) r[1]).longValue()));
    }
}
