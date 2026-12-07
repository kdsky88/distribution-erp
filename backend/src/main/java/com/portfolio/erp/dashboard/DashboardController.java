package com.portfolio.erp.dashboard;

import com.portfolio.erp.item.ItemDto;
import com.portfolio.erp.item.ItemRepository;
import com.portfolio.erp.order.SalesOrder;
import com.portfolio.erp.order.SalesOrderRepository;
import com.portfolio.erp.partner.PartnerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final ItemRepository items;
    private final PartnerRepository partners;
    private final SalesOrderRepository orders;

    public record MonthlySales(String month, long amount) {}

    public record Summary(long itemCount, long partnerCount, List<ItemDto.Response> lowStockItems,
                          List<MonthlySales> monthlySales, Map<SalesOrder.Status, Long> orderStatusCounts) {}

    @GetMapping("/summary")
    public Summary summary() {
        // 이번 달 포함 최근 6개월, 매출 없는 달은 0
        YearMonth now = YearMonth.now();
        Map<YearMonth, Long> sales = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) sales.put(now.minusMonths(i), 0L);
        orders.findByStatusAndOrderDateGreaterThanEqual(SalesOrder.Status.SHIPPED, now.minusMonths(5).atDay(1))
                .forEach(o -> sales.computeIfPresent(YearMonth.from(o.getOrderDate()), (k, v) -> v + o.getTotalAmount()));

        Map<SalesOrder.Status, Long> statusCounts = new LinkedHashMap<>();
        for (SalesOrder.Status s : SalesOrder.Status.values()) statusCounts.put(s, orders.countByStatus(s));

        return new Summary(items.count(), partners.count(),
                items.findLowStock().stream().map(ItemDto.Response::from).toList(),
                sales.entrySet().stream().map(e -> new MonthlySales(e.getKey().toString(), e.getValue())).toList(),
                statusCounts);
    }
}
