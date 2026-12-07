package com.portfolio.erp;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ADR-13 동시성 3종: ExecutorService + CountDownLatch로 동시에 출발시킨다.
 * 출고·입고 테스트는 스레드마다 업무일자를 달리한다 — 같은 날짜면 채번 행(ADR-07)에서 먼저 직렬화되어
 * 재고/주문 행 잠금 없이도 통과해버리므로, 검증 대상 잠금만 남기기 위함.
 */
class ConcurrencyTest extends IntegrationTest {

    /** 동시에 n개 요청을 보내고 (status, body)를 모은다. */
    private List<MockHttpServletResponse> runConcurrently(int n, IntFunction<Callable<MockHttpServletResponse>> task)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n), start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Callable<MockHttpServletResponse> c = task.apply(i);
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return c.call();
            }));
        }
        ready.await();
        start.countDown();
        List<MockHttpServletResponse> out = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : futures) out.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return out;
    }

    private static long count(List<MockHttpServletResponse> rs, int status, String code) {
        return rs.stream().filter(r -> {
            try {
                return r.getStatus() == status && (code == null || r.getContentAsString().contains("\"" + code + "\""));
            } catch (Exception e) {
                return false;
            }
        }).count();
    }

    @Test
    void shipmentRace_stock10_tenThreadsTakingThree_onlyThreeSucceed() throws Exception {
        // v2: 수주 10건×3을 확정하려면 가용 30이 필요 → 부산에 20을 두고, 경합 대상인 메인창고는 10
        stockIn(ITEM_X, MAIN, 10);
        stockIn(ITEM_X, BUSAN, 20);
        List<Long> orders = new ArrayList<>(), lines = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            long so = confirmedSo(ITEM_X, 3);
            orders.add(so);
            lines.add(firstLineId("/api/sales-orders/" + so));
        }

        List<MockHttpServletResponse> rs = runConcurrently(10, i -> () -> call("warehouse", HttpMethod.POST,
                "/api/sales-orders/" + orders.get(i) + "/shipments", Map.of("warehouseId", MAIN, "shipmentDate", TODAY.minusDays(i).toString(),
                        "lines", List.of(Map.of("salesOrderLineId", lines.get(i), "quantity", 3)))).andReturn().getResponse());

        long ok = count(rs, 201, null), insufficient = count(rs, 400, "INSUFFICIENT_STOCK");
        System.out.printf("[concurrency] shipment race: success=%d, insufficient=%d, finalStock=%d%n", ok, insufficient, stock(ITEM_X, MAIN));
        assertThat(ok).isEqualTo(3);
        assertThat(insufficient).isEqualTo(7);
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT SUM(quantity_change) FROM stock_ledger WHERE item_id = ? AND warehouse_id = ?",
                Integer.class, ITEM_X, MAIN)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM shipments", Long.class)).isEqualTo(3);
    }

    @Test
    void concurrentReceiptsOnSamePurchaseOrder_neverExceedOrderedQuantity() throws Exception {
        long po = confirmedPo(ITEM_X, 10);
        long lineId = firstLineId("/api/purchase-orders/" + po);

        List<MockHttpServletResponse> rs = runConcurrently(5, i -> () -> call("warehouse", HttpMethod.POST,
                "/api/purchase-orders/" + po + "/receipts", Map.of("warehouseId", MAIN, "receiptDate", TODAY.minusDays(i).toString(),
                        "lines", List.of(Map.of("purchaseOrderLineId", lineId, "quantity", 4)))).andReturn().getResponse());

        long ok = count(rs, 201, null), rejected = count(rs, 400, "VALIDATION_ERROR");
        int received = jdbc.queryForObject("SELECT received_quantity FROM purchase_order_lines WHERE id = ?", Integer.class, lineId);
        System.out.printf("[concurrency] same-PO receipts: success=%d, rejected=%d, received=%d/10, stock=%d%n",
                ok, rejected, received, stock(ITEM_X, MAIN));
        assertThat(ok).isEqualTo(2);
        assertThat(rejected).isEqualTo(3);
        assertThat(received).isEqualTo(8);
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(8);
        assertThat(orderStatus("/api/purchase-orders/" + po)).isEqualTo("PARTIAL");
    }

    @Test
    void documentNumbering_concurrentCreates_haveNoDuplicates() throws Exception {
        int n = 20;
        List<MockHttpServletResponse> rs = runConcurrently(n, i -> () -> call("purchase", HttpMethod.POST, "/api/purchase-orders",
                Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(), "lines", List.of(line(ITEM_X, 1, 1000))))
                .andReturn().getResponse());

        assertThat(count(rs, 201, null)).isEqualTo(n);
        Set<String> numbers = new TreeSet<>();
        for (MockHttpServletResponse r : rs) numbers.add(om.readTree(r.getContentAsString()).get("orderNo").asText());
        String prefix = "PO-" + TODAY.toString().replace("-", "") + "-";
        Set<String> expected = new TreeSet<>();
        for (int i = 1; i <= n; i++) expected.add(prefix + "%04d".formatted(i));
        System.out.printf("[concurrency] numbering: %d creates -> %d distinct numbers (%s .. %s)%n",
                n, numbers.size(), ((TreeSet<String>) numbers).first(), ((TreeSet<String>) numbers).last());
        assertThat(numbers).isEqualTo(expected); // 중복·결번 없음
    }

    @Test
    void concurrentConfirms_stock10_fiveOrdersOfThree_onlyThreeConfirmed() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        List<Long> orders = new ArrayList<>();
        for (int i = 0; i < 5; i++) orders.add(createSo(CUSTOMER_B, List.of(line(ITEM_X, 3, 1500))));

        List<MockHttpServletResponse> rs = runConcurrently(5, i -> () -> call("sales", HttpMethod.POST,
                "/api/sales-orders/" + orders.get(i) + "/confirm", null).andReturn().getResponse());

        long ok = count(rs, 200, null), rejected = count(rs, 400, "INSUFFICIENT_STOCK");
        int available = available(ITEM_X);
        System.out.printf("[concurrency] concurrent confirms: success=%d, rejected=%d, available=%d%n", ok, rejected, available);
        assertThat(ok).isEqualTo(3);
        assertThat(rejected).isEqualTo(2);
        assertThat(available).isEqualTo(1);
    }

    @Test
    void concurrentSalesReturnsOnSameShipment_neverExceedShippedQuantity() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        long so = confirmedSo(ITEM_X, 10);
        com.fasterxml.jackson.databind.JsonNode shipment = json(ship(so, MAIN, 10));
        long shipmentId = shipment.get("id").asLong(), lineId = shipment.get("lines").get(0).get("id").asLong();

        // 스레드마다 반품일을 달리해 채번 행 직렬화를 배제 → 출고 전표 행 잠금만 검증
        List<MockHttpServletResponse> rs = runConcurrently(5, i -> () -> call("warehouse", HttpMethod.POST,
                "/api/shipments/" + shipmentId + "/returns", Map.of("returnDate", TODAY.minusDays(i).toString(), "reason", "r",
                        "lines", List.of(Map.of("shipmentLineId", lineId, "quantity", 4)))).andReturn().getResponse());

        long ok = count(rs, 201, null), rejected = count(rs, 400, "VALIDATION_ERROR");
        int returned = jdbc.queryForObject("SELECT returned_quantity FROM shipment_lines WHERE id = ?", Integer.class, lineId);
        System.out.printf("[concurrency] same-shipment returns: success=%d, rejected=%d, returned=%d/10, stock=%d%n",
                ok, rejected, returned, stock(ITEM_X, MAIN));
        assertThat(ok).isEqualTo(2);
        assertThat(rejected).isEqualTo(3);
        assertThat(returned).isEqualTo(8);
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(8);
    }
}
