package com.portfolio.erp.common;

import com.portfolio.erp.auth.User;
import com.portfolio.erp.auth.UserRepository;
import com.portfolio.erp.item.ItemDto;
import com.portfolio.erp.item.ItemService;
import com.portfolio.erp.order.OrderDto;
import com.portfolio.erp.order.OrderService;
import com.portfolio.erp.partner.Partner;
import com.portfolio.erp.partner.PartnerDto;
import com.portfolio.erp.partner.PartnerService;
import com.portfolio.erp.stock.StockDto;
import com.portfolio.erp.stock.StockMovement;
import com.portfolio.erp.stock.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 빈 DB일 때만 데모 데이터 생성. 서비스 계층을 거쳐 재고/주문 정합성을 유지한다. */
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final ItemService itemService;
    private final PartnerService partnerService;
    private final StockService stockService;
    private final OrderService orderService;

    private final Map<String, ItemDto.Response> itemsByCode = new HashMap<>();
    private final List<Long> customers = new ArrayList<>();

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        users.save(new User("admin", passwordEncoder.encode("admin1234"), "관리자", User.Role.ADMIN));
        users.save(new User("staff", passwordEncoder.encode("staff1234"), "김직원", User.Role.STAFF));

        // code, name, unit, unitPrice, safetyStock, 초기 입고량
        Object[][] items = {
                {"ITM-001", "노트북 15인치", "EA", 1_350_000L, 10, 40},
                {"ITM-002", "27인치 모니터", "EA", 320_000L, 15, 50},
                {"ITM-003", "무선 키보드", "EA", 45_000L, 30, 120},
                {"ITM-004", "무선 마우스", "EA", 25_000L, 30, 150},
                {"ITM-005", "USB-C 도킹스테이션", "EA", 180_000L, 10, 12},
                {"ITM-006", "A4 복사용지", "BOX", 28_000L, 50, 200},
                {"ITM-007", "레이저 프린터 토너", "EA", 89_000L, 20, 15},
                {"ITM-008", "사무용 의자", "EA", 210_000L, 8, 20},
                {"ITM-009", "HDMI 케이블 2m", "EA", 9_000L, 100, 80},
                {"ITM-010", "외장 SSD 1TB", "EA", 150_000L, 10, 35},
        };
        for (Object[] i : items) {
            ItemDto.Response item = itemService.create(
                    new ItemDto.Request((String) i[0], (String) i[1], (String) i[2], (Long) i[3], (Integer) i[4]));
            itemsByCode.put(item.code(), item);
            stockService.create(new StockDto.Request(item.id(), StockMovement.Type.IN, (Integer) i[5], "기초 재고 입고"), "admin");
        }

        partner("(주)한빛전자", Partner.Type.CUSTOMER, "110-81-12345", "이영희", "02-1234-5678", "order@hanbit.example.com");
        partner("대성상사", Partner.Type.CUSTOMER, "220-86-23456", "박민수", "031-234-5678", "buy@daesung.example.com");
        partner("미래오피스(주)", Partner.Type.CUSTOMER, "130-81-34567", "최지은", "02-345-6789", "purchase@mirae.example.com");
        partner("삼보부품(주)", Partner.Type.SUPPLIER, "120-81-45678", "정호준", "032-456-7890", "sales@sambo.example.com");
        partner("글로벌테크 유통", Partner.Type.SUPPLIER, "211-87-56789", "한서연", "02-567-8901", "biz@globaltech.example.com");
        partner("한국사무용품", Partner.Type.SUPPLIER, "105-86-67890", "윤재원", "051-678-9012", "contact@kos.example.com");

        // 최근 6개월 출고 완료 주문 (대시보드 월별 매출)
        shipped(5, 0, line("ITM-001", 3), line("ITM-002", 3));
        shipped(4, 1, line("ITM-003", 10), line("ITM-004", 10));
        shipped(3, 2, line("ITM-008", 4), line("ITM-006", 20));
        shipped(2, 0, line("ITM-001", 5), line("ITM-005", 3));
        shipped(1, 1, line("ITM-010", 6), line("ITM-002", 5));
        shipped(1, 0, line("ITM-006", 30));
        shipped(0, 2, line("ITM-001", 2), line("ITM-005", 2), line("ITM-009", 10));

        LocalDate today = LocalDate.now();
        Long confirmed = orderService.create(order(today, 0, line("ITM-002", 4))).id();
        orderService.confirm(confirmed);
        orderService.create(order(today, 1, line("ITM-003", 5), line("ITM-004", 5)));
        orderService.cancel(orderService.create(order(today.minusDays(3), 2, line("ITM-008", 2))).id());

        stockService.create(new StockDto.Request(id("ITM-006"), StockMovement.Type.OUT, 10, "사내 사용"), "staff");
        stockService.create(new StockDto.Request(id("ITM-003"), StockMovement.Type.ADJUST, -2, "재고 실사 차이"), "admin");
    }

    private void partner(String name, Partner.Type type, String bizNo, String contact, String phone, String email) {
        PartnerDto.Response p = partnerService.create(new PartnerDto.Request(name, type, bizNo, contact, phone, email));
        if (type == Partner.Type.CUSTOMER) customers.add(p.id());
    }

    private void shipped(int monthsAgo, int customer, OrderDto.LineRequest... lines) {
        LocalDate date = YearMonth.now().minusMonths(monthsAgo).atDay(5);
        if (date.isAfter(LocalDate.now())) date = LocalDate.now();
        Long id = orderService.create(order(date, customer, lines)).id();
        orderService.confirm(id);
        orderService.ship(id, "admin");
    }

    private OrderDto.Request order(LocalDate date, int customer, OrderDto.LineRequest... lines) {
        return new OrderDto.Request(customers.get(customer), date, List.of(lines));
    }

    private OrderDto.LineRequest line(String code, int qty) {
        return new OrderDto.LineRequest(id(code), qty, itemsByCode.get(code).unitPrice());
    }

    private Long id(String code) {
        return itemsByCode.get(code).id();
    }
}
