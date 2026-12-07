package com.portfolio.erp.dashboard;

import com.portfolio.erp.common.OrderStatus;
import com.portfolio.erp.common.Specs;
import com.portfolio.erp.dashboard.dto.DashboardSummary;
import com.portfolio.erp.item.ItemRepository;
import com.portfolio.erp.partner.PartnerRepository;
import com.portfolio.erp.purchase.GoodsReceiptRepository;
import com.portfolio.erp.purchase.PurchaseOrderRepository;
import com.portfolio.erp.purchase.PurchaseReturnRepository;
import com.portfolio.erp.sales.SalesOrderRepository;
import com.portfolio.erp.sales.SalesReturnRepository;
import com.portfolio.erp.sales.ShipmentRepository;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.warehouse.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final PurchaseReturnRepository purchaseReturns;
    private final SalesReturnRepository salesReturns;
    private final StockService stockService;

    /**
     * 기준정보 수는 활성 건수. 월별 금액은 실제 입고·출고 기준(04 §9)에서 반품을 뺀 순액(07 §5.3, 반품일 기준 월).
     * 서울 기준 이번 달 포함 6개월.
     */
    @Transactional(readOnly = true)
    public DashboardSummary summary() {
        YearMonth thisMonth = YearMonth.now(Specs.SEOUL);
        LocalDate from = thisMonth.minusMonths(5).atDay(1);
        Map<String, Long> purchase = net(receipts.monthlyAmounts(from), purchaseReturns.monthlyAmounts(from));
        Map<String, Long> sales = net(shipments.monthlyAmounts(from), salesReturns.monthlyAmounts(from));
        List<DashboardSummary.Monthly> monthly = IntStream.rangeClosed(0, 5)
                .mapToObj(i -> thisMonth.minusMonths(5 - i).toString())
                .map(m -> new DashboardSummary.Monthly(m, purchase.getOrDefault(m, 0L), sales.getOrDefault(m, 0L)))
                .toList();
        return new DashboardSummary(items.countByActiveTrue(), partners.countByActiveTrue(), warehouses.countByActiveTrue(),
                purchaseOrders.countByStatusIn(OPEN), salesOrders.countByStatusIn(OPEN),
                stockService.search(null, null, true, PageRequest.of(0, 10)).content(), monthly);
    }

    private static Map<String, Long> net(List<Object[]> gross, List<Object[]> returned) {
        Map<String, Long> result = new HashMap<>();
        gross.forEach(r -> result.merge((String) r[0], ((Number) r[1]).longValue(), Long::sum));
        returned.forEach(r -> result.merge((String) r[0], -((Number) r[1]).longValue(), Long::sum));
        return result;
    }
}
