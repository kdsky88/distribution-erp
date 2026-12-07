package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 01-requirements §6 인수 시나리오 5개. */
class AcceptanceScenarioTest extends IntegrationTest {

    @Test
    @DisplayName("1. 발주 100 → 확정 → 60 입고(PARTIAL) → 40 입고(COMPLETED), 메인창고 +100, 이력 2건")
    void partialThenFullReceipt() throws Exception {
        long po = createPo(SUPPLIER_A, List.of(line(ITEM_X, 100, 1000)));
        post("purchase", "/api/purchase-orders/" + po + "/confirm", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));

        receive(po, MAIN, 60).andExpect(status().isCreated()).andExpect(jsonPath("$.receiptNo").value(
                "GR-%s-0001".formatted(TODAY.toString().replace("-", ""))));
        assertThat(orderStatus("/api/purchase-orders/" + po)).isEqualTo("PARTIAL");
        receive(po, MAIN, 40).andExpect(status().isCreated());

        JsonNode detail = json(get("admin", "/api/purchase-orders/" + po));
        assertThat(detail.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(detail.get("lines").get(0).get("processedQuantity").asInt()).isEqualTo(100);
        assertThat(detail.get("lines").get(0).get("remainingQuantity").asInt()).isZero();
        assertThat(detail.get("receipts")).hasSize(2);
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(100);
        JsonNode ledger = json(get("admin", "/api/stock-ledger?itemId=" + ITEM_X + "&warehouseId=" + MAIN));
        assertThat(ledger.get("totalElements").asInt()).isEqualTo(2);
        assertThat(ledger.get("content").get(0).get("type").asText()).isEqualTo("RECEIPT");
        assertThat(ledger.get("content").get(0).get("balanceAfter").asInt()).isEqualTo(100);
        assertThat(ledger.get("content").get(0).get("refNo").asText()).startsWith("GR-");
    }

    @Test
    @DisplayName("2. 수주 30 → 확정 → 재고 없는 창고 출고 거부(400), 메인창고 출고 성공")
    void shipmentRejectsWarehouseWithoutStock() throws Exception {
        stockIn(ITEM_X, MAIN, 100);
        long so = confirmedSo(ITEM_X, 30);

        ship(so, BUSAN, 30).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        assertThat(orderStatus("/api/sales-orders/" + so)).isEqualTo("CONFIRMED"); // 전체 롤백
        assertThat(jdbc.queryForObject("SELECT count(*) FROM shipments", Long.class)).isZero();

        ship(so, MAIN, 30).andExpect(status().isCreated()).andExpect(jsonPath("$.lines[0].quantity").value(30));
        assertThat(orderStatus("/api/sales-orders/" + so)).isEqualTo("COMPLETED");
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(70);
    }

    @Test
    @DisplayName("3. 두 출고가 동시에 마지막 재고를 가져가면 하나만 성공")
    void concurrentLastUnitOnlyOneWins() throws Exception {
        // v2: 가용재고 이상은 확정할 수 없으므로 10개로 두 수주(5+5)를 확정한 뒤, 메인창고 재고만 5로 줄인다(부산으로 이동)
        stockIn(ITEM_X, MAIN, 10);
        long so1 = confirmedSo(ITEM_X, 5);
        long so2 = confirmedSo(ITEM_X, 5);
        post("warehouse", "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", BUSAN,
                "transferDate", TODAY.toString(), "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 5))))
                .andExpect(status().isCreated());
        long line1 = firstLineId("/api/sales-orders/" + so1), line2 = firstLineId("/api/sales-orders/" + so2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = List.of(so1, so2).stream().map(so -> pool.submit(() -> {
            start.await();
            long lineId = so == so1 ? line1 : line2;
            return post("warehouse", "/api/sales-orders/" + so + "/shipments", Map.of("warehouseId", MAIN,
                    "shipmentDate", TODAY.toString(), "lines", List.of(Map.of("salesOrderLineId", lineId, "quantity", 5))))
                    .andReturn().getResponse().getStatus();
        })).toList();
        start.countDown();
        List<Integer> codes = List.of(results.get(0).get(10, TimeUnit.SECONDS), results.get(1).get(10, TimeUnit.SECONDS));
        pool.shutdown();

        assertThat(codes).containsExactlyInAnyOrder(201, 400);
        assertThat(stock(ITEM_X, MAIN)).isZero();
    }

    @Test
    @DisplayName("4. 메인→부산 20 이동: 합계 불변, 양 창고 각각 이력")
    void transferKeepsTotal() throws Exception {
        stockIn(ITEM_X, MAIN, 100);
        post("warehouse", "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", BUSAN,
                "transferDate", TODAY.toString(), "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 20))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferNo").value(org.hamcrest.Matchers.startsWith("TR-")));

        assertThat(stock(ITEM_X, MAIN)).isEqualTo(80);
        assertThat(stock(ITEM_X, BUSAN)).isEqualTo(20);
        JsonNode row = json(get("sales", "/api/stocks?keyword=X")).get("content").get(0);
        assertThat(row.get("totalQuantity").asInt()).isEqualTo(100);
        assertThat(row.get("byWarehouse")).hasSize(2);
        assertThat(json(get("admin", "/api/stock-ledger?warehouseId=" + MAIN + "&type=TRANSFER_OUT"))
                .get("content").get(0).get("quantityChange").asInt()).isEqualTo(-20);
        assertThat(json(get("admin", "/api/stock-ledger?warehouseId=" + BUSAN + "&type=TRANSFER_IN"))
                .get("content").get(0).get("quantityChange").asInt()).isEqualTo(20);
    }

    @Test
    @DisplayName("5. ADMIN이 감사 로그에서 '어제 발주 확정한 사람'을 찾는다")
    void auditFindsYesterdaysConfirmer() throws Exception {
        long po = confirmedPo(ITEM_X, 10); // purchase 사용자가 확정
        // 테스트에서 "어제"를 만들기 위해 기록 시각만 하루 전으로 옮긴다
        jdbc.update("UPDATE audit_logs SET created_at = created_at - interval '1 day' WHERE action = 'CONFIRM'");
        String yesterday = TODAY.minusDays(1).toString();

        JsonNode logs = json(get("admin", "/api/audit-logs?action=CONFIRM&targetType=PURCHASE_ORDER&from=%s&to=%s"
                .formatted(yesterday, yesterday)).andExpect(status().isOk()));
        assertThat(logs.get("totalElements").asInt()).isEqualTo(1);
        JsonNode log = logs.get("content").get(0);
        assertThat(log.get("username").asText()).isEqualTo("purchase");
        assertThat(log.get("targetId").asLong()).isEqualTo(po);
        assertThat(log.get("detail").get("to").asText()).isEqualTo("CONFIRMED");

        assertThat(json(get("admin", "/api/audit-logs?action=CONFIRM&from=" + TODAY)).get("totalElements").asInt()).isZero();
    }
}
