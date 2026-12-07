package com.portfolio.erp.common.seed;

import com.portfolio.erp.common.Specs;
import com.portfolio.erp.common.security.AuthUser;
import com.portfolio.erp.item.ItemService;
import com.portfolio.erp.item.dto.ItemRequest;
import com.portfolio.erp.item.dto.ItemResponse;
import com.portfolio.erp.partner.PartnerService;
import com.portfolio.erp.partner.PartnerType;
import com.portfolio.erp.partner.dto.PartnerRequest;
import com.portfolio.erp.purchase.GoodsReceiptService;
import com.portfolio.erp.purchase.PurchaseReturnService;
import com.portfolio.erp.purchase.dto.GoodsReceiptResponse;
import com.portfolio.erp.purchase.dto.PurchaseReturnRequest;
import com.portfolio.erp.purchase.PurchaseOrderService;
import com.portfolio.erp.purchase.dto.PurchaseOrderRequest;
import com.portfolio.erp.purchase.dto.PurchaseOrderResponse;
import com.portfolio.erp.purchase.dto.ReceiptRequest;
import com.portfolio.erp.sales.SalesOrderService;
import com.portfolio.erp.sales.SalesReturnService;
import com.portfolio.erp.sales.dto.SalesReturnRequest;
import com.portfolio.erp.sales.dto.ShipmentResponse;
import com.portfolio.erp.sales.ShipmentService;
import com.portfolio.erp.sales.dto.SalesOrderRequest;
import com.portfolio.erp.sales.dto.SalesOrderResponse;
import com.portfolio.erp.sales.dto.ShipmentRequest;
import com.portfolio.erp.stock.StockService;
import com.portfolio.erp.stock.adjustment.StockAdjustmentService;
import com.portfolio.erp.stock.adjustment.dto.AdjustmentRequest;
import com.portfolio.erp.stock.transfer.StockTransferService;
import com.portfolio.erp.stock.transfer.dto.TransferRequest;
import com.portfolio.erp.user.Role;
import com.portfolio.erp.user.User;
import com.portfolio.erp.user.UserRepository;
import com.portfolio.erp.warehouse.WarehouseService;
import com.portfolio.erp.warehouse.dto.WarehouseRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Supplier;

/**
 * ADR-16: 빈 DB일 때만, 서비스 메서드를 호출해 데모 데이터를 만든다 (발주→확정→입고… → 불변식 유지).
 * 과거 문서는 업무일자만 과거로 지정, created_at은 실제 생성 시각.
 */
@Slf4j
@Component
@Profile({"local", "docker"})
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final WarehouseService warehouseService;
    private final ItemService itemService;
    private final PartnerService partnerService;
    private final PurchaseOrderService purchaseOrderService;
    private final GoodsReceiptService receiptService;
    private final SalesOrderService salesOrderService;
    private final ShipmentService shipmentService;
    private final StockTransferService transferService;
    private final StockAdjustmentService adjustmentService;
    private final StockService stockService;
    private final SalesReturnService salesReturnService;
    private final PurchaseReturnService purchaseReturnService;

    private final Map<String, User> users = new HashMap<>();
    private final List<ItemResponse> items = new ArrayList<>();
    private final List<Long> suppliers = new ArrayList<>();
    private final List<Long> customers = new ArrayList<>();
    private Long main, busan, daejeon;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) return;
        try {
            seed();
            log.info("Seed data created");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void seed() {
        user("admin", "admin1234", "관리자", Role.ADMIN);
        user("purchase", "purchase1234", "김구매", Role.PURCHASE);
        user("sales", "sales1234", "이영업", Role.SALES);
        user("warehouse", "warehouse1234", "박창고", Role.WAREHOUSE);

        as("admin", () -> {
            main = warehouseService.create(new WarehouseRequest("WH-MAIN", "메인창고", "경기도 용인시 처인구 물류로 1", null)).id();
            busan = warehouseService.create(new WarehouseRequest("WH-BUSAN", "부산창고", "부산광역시 강서구 녹산산단로 20", null)).id();
            daejeon = warehouseService.create(new WarehouseRequest("WH-DAEJEON", "대전창고", "대전광역시 대덕구 신일동로 5", null)).id();
            // code, name, unit, 매입가, 판매가, 안전재고 — 마지막 3개는 안전재고 미달 데모용
            Object[][] itemRows = {
                    {"ITM-001", "노트북 15인치", "EA", 1_100_000L, 1_350_000L, 20},
                    {"ITM-002", "27인치 모니터", "EA", 250_000L, 320_000L, 20},
                    {"ITM-003", "무선 키보드", "EA", 32_000L, 45_000L, 30},
                    {"ITM-004", "무선 마우스", "EA", 17_000L, 25_000L, 30},
                    {"ITM-005", "USB-C 도킹스테이션", "EA", 140_000L, 180_000L, 15},
                    {"ITM-006", "A4 복사용지", "BOX", 21_000L, 28_000L, 40},
                    {"ITM-007", "레이저 프린터", "EA", 280_000L, 360_000L, 10},
                    {"ITM-008", "사무용 의자", "EA", 160_000L, 210_000L, 10},
                    {"ITM-009", "HDMI 케이블 2m", "EA", 6_000L, 9_000L, 40},
                    {"ITM-010", "외장 SSD 1TB", "EA", 110_000L, 150_000L, 20},
                    {"ITM-011", "웹캠 FHD", "EA", 45_000L, 65_000L, 20},
                    {"ITM-012", "멀티탭 6구", "EA", 12_000L, 18_000L, 30},
                    {"ITM-013", "레이저 프린터 토너", "EA", 65_000L, 89_000L, 20},
                    {"ITM-014", "화이트보드 마커 세트", "SET", 5_000L, 8_000L, 30},
                    {"ITM-015", "문서 세단기", "EA", 190_000L, 250_000L, 15},
            };
            for (Object[] r : itemRows) {
                items.add(itemService.create(new ItemRequest((String) r[0], (String) r[1], (String) r[2],
                        (Long) r[3], (Long) r[4], (Integer) r[5], null)));
            }
            partner("삼보부품(주)", PartnerType.SUPPLIER, "120-81-45678", "정호준", "032-456-7890", "sales@sambo.example.com");
            partner("글로벌테크 유통", PartnerType.SUPPLIER, "211-87-56789", "한서연", "02-567-8901", "biz@globaltech.example.com");
            partner("한국사무용품(주)", PartnerType.SUPPLIER, "105-86-67890", "윤재원", "051-678-9012", "contact@kos.example.com");
            partner("대한IT솔루션", PartnerType.SUPPLIER, "314-81-11223", "오세훈", "042-111-2233", "order@daehanit.example.com");
            partner("(주)한빛전자", PartnerType.CUSTOMER, "110-81-12345", "이영희", "02-1234-5678", "order@hanbit.example.com");
            partner("대성상사", PartnerType.CUSTOMER, "220-86-23456", "박민수", "031-234-5678", "buy@daesung.example.com");
            partner("미래오피스(주)", PartnerType.CUSTOMER, "130-81-34567", "최지은", "02-345-6789", "purchase@mirae.example.com");
            partner("스마트리테일", PartnerType.CUSTOMER, "617-86-44556", "강다은", "051-445-5667", "md@smartretail.example.com");
            partner("오피스허브(주)", PartnerType.BOTH, "201-81-77889", "임도현", "02-778-8990", "trade@officehub.example.com");
            partner("에이스유통", PartnerType.BOTH, "409-86-99001", "송하린", "062-990-0112", "ace@aceretail.example.com");
            return null;
        });

        // 최근 6개월: 매월 품목 그룹(4개씩 순환) 발주→전량 입고(3일), 수주→출고(15일)
        Map<Integer, GoodsReceiptResponse> monthlyReceipts = new HashMap<>();
        Map<Integer, ShipmentResponse> monthlyShipments = new HashMap<>();
        for (int m = 5; m >= 0; m--) {
            int base = (m % 3) * 4;
            List<Integer> group = List.of(base, base + 1, base + 2, base + 3);
            Long po = confirmedPo(suppliers.get(m % suppliers.size()), date(m, 3), group, 60);
            monthlyReceipts.put(m, receiveAll(po, main, date(m, 3)));
            Long so = confirmedSo(customers.get(m % customers.size()), date(m, 12), group, 20);
            monthlyShipments.put(m, shipAll(so, main, date(m, 15)));
        }
        // 안전재고 미달 데모 품목 (ITM-013~015): 소량만 입고
        receiveAll(confirmedPo(suppliers.get(2), date(4, 8), List.of(12, 13, 14), 5), main, date(4, 9));

        // 진행 중·종료 상태 문서들
        LocalDate today = LocalDate.now(Specs.SEOUL);
        confirmedPo(suppliers.get(0), today.minusDays(2), List.of(0, 1), 30);                       // CONFIRMED
        PurchaseOrderResponse partialPo = as("purchase", () -> purchaseOrderService.confirm(
                po(suppliers.get(1), today.minusDays(10), List.of(2, 3), 40).id()));
        as("warehouse", () -> receiptService.receive(partialPo.id(), new ReceiptRequest(busan, today.minusDays(5),
                List.of(new ReceiptRequest.Line(partialPo.lines().get(0).id(), 20)))));          // PARTIAL
        PurchaseOrderResponse closedPo = as("purchase", () -> purchaseOrderService.confirm(
                po(suppliers.get(2), date(1, 5), List.of(4), 50).id()));
        as("warehouse", () -> receiptService.receive(closedPo.id(), new ReceiptRequest(main, date(1, 7),
                List.of(new ReceiptRequest.Line(closedPo.lines().get(0).id(), 30)))));
        as("purchase", () -> purchaseOrderService.close(closedPo.id()));                             // CLOSED
        po(suppliers.get(3), today, List.of(5), 10);                                                  // DRAFT
        as("purchase", () -> purchaseOrderService.cancel(po(suppliers.get(4), today.minusDays(1), List.of(6), 10).id())); // CANCELLED

        confirmedSo(customers.get(0), today.minusDays(1), List.of(0, 1), 10);                       // CONFIRMED
        SalesOrderResponse partialSo = as("sales", () -> salesOrderService.confirm(
                so(customers.get(1), today.minusDays(6), List.of(2, 3), 20).id()));
        as("warehouse", () -> shipmentService.ship(partialSo.id(), new ShipmentRequest(main, today.minusDays(4),
                List.of(new ShipmentRequest.Line(partialSo.lines().get(0).id(), 10)))));         // PARTIAL
        SalesOrderResponse closedSo = as("sales", () -> salesOrderService.confirm(
                so(customers.get(4), date(1, 10), List.of(9), 20).id()));
        as("warehouse", () -> shipmentService.ship(closedSo.id(), new ShipmentRequest(main, date(1, 12),
                List.of(new ShipmentRequest.Line(closedSo.lines().get(0).id(), 15)))));
        as("sales", () -> salesOrderService.close(closedSo.id()));                                   // CLOSED
        so(customers.get(2), today, List.of(7), 5);                                                   // DRAFT
        as("sales", () -> salesOrderService.cancel(so(customers.get(3), today, List.of(8), 5).id())); // CANCELLED

        // v2 반품 (최근 2개월 내): 판매 반품 2건, 구매 반품 1건 (07 §5.5)
        ShipmentResponse lastMonthShipment = monthlyShipments.get(1);
        as("warehouse", () -> salesReturnService.create(lastMonthShipment.id(), new SalesReturnRequest(null, date(1, 20),
                "고객 단순 변심", List.of(new SalesReturnRequest.Line(lastMonthShipment.lines().get(0).id(), 3)))));
        ShipmentResponse thisMonthShipment = monthlyShipments.get(0);
        as("warehouse", () -> salesReturnService.create(thisMonthShipment.id(), new SalesReturnRequest(busan, today,
                "포장 파손으로 교환 요청", List.of(new SalesReturnRequest.Line(thisMonthShipment.lines().get(1).id(), 2)))));
        GoodsReceiptResponse lastMonthReceipt = monthlyReceipts.get(1);
        as("warehouse", () -> purchaseReturnService.create(lastMonthReceipt.id(), new PurchaseReturnRequest(null, date(1, 25),
                "초기 불량", List.of(new PurchaseReturnRequest.Line(lastMonthReceipt.lines().get(1).id(), 5)))));

        // 창고 이동·재고 조정
        as("warehouse", () -> transferService.create(new TransferRequest(main, busan, date(1, 20), "부산 거점 보충",
                List.of(new TransferRequest.Line(items.get(0).id(), 15), new TransferRequest.Line(items.get(1).id(), 15)))));
        as("warehouse", () -> transferService.create(new TransferRequest(main, daejeon, today.minusDays(3), "대전 신규 거점",
                List.of(new TransferRequest.Line(items.get(4).id(), 10), new TransferRequest.Line(items.get(5).id(), 10)))));
        int ssd = stockService.search("ITM-010", main, false, org.springframework.data.domain.PageRequest.of(0, 1))
                .content().get(0).byWarehouse().stream().filter(w -> w.warehouseId().equals(main)).findFirst().orElseThrow().quantity();
        as("warehouse", () -> adjustmentService.create(new AdjustmentRequest(main, "정기 실사: 파손 2개 폐기",
                List.of(new AdjustmentRequest.Line(items.get(9).id(), ssd - 2)))));
        as("warehouse", () -> adjustmentService.create(new AdjustmentRequest(daejeon, "입고 누락분 반영",
                List.of(new AdjustmentRequest.Line(items.get(4).id(), 11)))));
    }

    private void user(String username, String password, String name, Role role) {
        users.put(username, userRepository.save(new User(username, passwordEncoder.encode(password), name, role)));
    }

    private void partner(String name, PartnerType type, String bizNo, String contact, String phone, String email) {
        Long id = partnerService.create(new PartnerRequest(name, type, bizNo, contact, phone, email, null)).id();
        if (type.canSupply()) suppliers.add(id);
        if (type.canBuy()) customers.add(id);
    }

    private PurchaseOrderResponse po(Long supplierId, LocalDate date, List<Integer> itemIdx, int qty) {
        return as("purchase", () -> purchaseOrderService.create(new PurchaseOrderRequest(supplierId, date, date.plusDays(7),
                null, null, itemIdx.stream().map(i -> new PurchaseOrderRequest.Line(items.get(i).id(), qty,
                        items.get(i).purchasePrice())).toList())));
    }

    private Long confirmedPo(Long supplierId, LocalDate date, List<Integer> itemIdx, int qty) {
        Long id = po(supplierId, date, itemIdx, qty).id();
        as("purchase", () -> purchaseOrderService.confirm(id));
        return id;
    }

    private GoodsReceiptResponse receiveAll(Long poId, Long warehouseId, LocalDate date) {
        PurchaseOrderResponse po = purchaseOrderService.get(poId);
        return as("warehouse", () -> receiptService.receive(poId, new ReceiptRequest(warehouseId, date,
                po.lines().stream().map(l -> new ReceiptRequest.Line(l.id(), l.remainingQuantity())).toList())));
    }

    private SalesOrderResponse so(Long customerId, LocalDate date, List<Integer> itemIdx, int qty) {
        return as("sales", () -> salesOrderService.create(new SalesOrderRequest(customerId, date, date.plusDays(5),
                null, null, itemIdx.stream().map(i -> new SalesOrderRequest.Line(items.get(i).id(), qty,
                        items.get(i).salesPrice())).toList())));
    }

    private Long confirmedSo(Long customerId, LocalDate date, List<Integer> itemIdx, int qty) {
        Long id = so(customerId, date, itemIdx, qty).id();
        as("sales", () -> salesOrderService.confirm(id));
        return id;
    }

    private ShipmentResponse shipAll(Long soId, Long warehouseId, LocalDate date) {
        SalesOrderResponse so = salesOrderService.get(soId);
        return as("warehouse", () -> shipmentService.ship(soId, new ShipmentRequest(warehouseId, date,
                so.lines().stream().map(l -> new ShipmentRequest.Line(l.id(), l.remainingQuantity())).toList())));
    }

    /** monthsAgo개월 전 day일, 단 미래면 오늘. */
    private static LocalDate date(int monthsAgo, int day) {
        LocalDate today = LocalDate.now(Specs.SEOUL);
        LocalDate d = YearMonth.from(today).minusMonths(monthsAgo).atDay(day);
        return d.isAfter(today) ? today : d;
    }

    /** 서비스는 SecurityContext의 사용자를 처리자로 기록하므로 역할별 사용자로 실행한다. */
    private <T> T as(String username, Supplier<T> action) {
        User u = users.get(username);
        AuthUser principal = new AuthUser(u.getId(), u.getUsername(), u.getRole());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
        return action.get();
    }
}
