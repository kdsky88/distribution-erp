package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 상태 전이: 허용 경로와 409 INVALID_STATUS, 잔량 초과 400, 동시 수정 409 (API 레벨). */
class OrderStatusTransitionTest extends IntegrationTest {

    private static final String PO = "/api/purchase-orders/";
    private static final String SO = "/api/sales-orders/";

    private void expectInvalid(String user, String url) throws Exception {
        post(user, url, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    void draftCanBeConfirmedOnceAndCancelled() throws Exception {
        long po = createPo(SUPPLIER_A, List.of(line(ITEM_X, 10, 1000)));
        expectInvalid("purchase", PO + po + "/close");                 // DRAFT → CLOSE ✗
        receive(po, MAIN, 1).andExpect(status().isConflict());           // DRAFT 입고 ✗
        post("purchase", PO + po + "/confirm", null).andExpect(status().isOk());
        expectInvalid("purchase", PO + po + "/confirm");               // CONFIRMED → CONFIRM ✗
        put("purchase", PO + po, Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(), "version", 1,
                "lines", List.of(line(ITEM_X, 5, 1000)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS")); // CONFIRMED 수정 ✗
        post("purchase", PO + po + "/cancel", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED")); // 입고 0건 CONFIRMED → CANCEL ✓
        expectInvalid("purchase", PO + po + "/cancel");
        expectInvalid("purchase", PO + po + "/confirm");
        receive(po, MAIN, 1).andExpect(status().isConflict());           // CANCELLED 입고 ✗

        long draft = createPo(SUPPLIER_A, List.of(line(ITEM_X, 10, 1000)));
        post("purchase", PO + draft + "/cancel", null).andExpect(jsonPath("$.status").value("CANCELLED")); // DRAFT → CANCEL ✓
    }

    @Test
    void partialCanOnlyBeClosedAndClosedTakesNoMoreReceipts() throws Exception {
        long po = confirmedPo(ITEM_X, 10);
        receive(po, MAIN, 4).andExpect(status().isCreated());
        expectInvalid("purchase", PO + po + "/cancel");                // PARTIAL → CANCEL ✗ (입고 이력 있음)
        receive(po, MAIN, 7).andExpect(status().isBadRequest())          // 잔량(6) 초과 ✗
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        post("purchase", PO + po + "/close", null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        receive(po, MAIN, 1).andExpect(status().isConflict());           // CLOSED 입고 ✗
        expectInvalid("purchase", PO + po + "/close");
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(4);
    }

    @Test
    void completedIsTerminal() throws Exception {
        long po = confirmedPo(ITEM_X, 10);
        receive(po, MAIN, 10).andExpect(status().isCreated());
        assertThat(orderStatus(PO + po)).isEqualTo("COMPLETED");
        expectInvalid("purchase", PO + po + "/cancel");
        expectInvalid("purchase", PO + po + "/close");
        receive(po, MAIN, 1).andExpect(status().isConflict());
    }

    @Test
    void salesOrderMirrorsPurchaseOrder() throws Exception {
        stockIn(ITEM_X, MAIN, 50);
        long so = createSo(CUSTOMER_B, List.of(line(ITEM_X, 10, 1500)));
        ship(so, MAIN, 1).andExpect(status().isConflict());              // DRAFT 출고 ✗
        post("sales", SO + so + "/confirm", null).andExpect(status().isOk());
        ship(so, MAIN, 3).andExpect(status().isCreated());
        assertThat(orderStatus(SO + so)).isEqualTo("PARTIAL");
        expectInvalid("sales", SO + so + "/cancel");                   // 출고 이력 있음 ✗
        post("sales", SO + so + "/close", null).andExpect(jsonPath("$.status").value("CLOSED"));
        ship(so, MAIN, 1).andExpect(status().isConflict());
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(47);
    }

    @Test
    void draftUpdateUsesOptimisticVersion() throws Exception {
        long po = createPo(SUPPLIER_A, List.of(line(ITEM_X, 10, 1000)));
        JsonNode v0 = json(get("purchase", PO + po));
        assertThat(v0.get("version").asLong()).isZero();

        // 라인만 바꿔도(헤더 동일) version이 오르고 라인은 전체 교체된다
        JsonNode v1 = json(put("purchase", PO + po, Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(),
                "version", 0, "lines", List.of(line(ITEM_X, 20, 1000), line(ITEM_Y, 1, 2000)))).andExpect(status().isOk()));
        assertThat(v1.get("version").asLong()).isGreaterThan(0);
        assertThat(v1.get("lines")).hasSize(2);
        assertThat(v1.get("totalAmount").asLong()).isEqualTo(22_000);

        // 옛 version으로 수정 → 409 CONCURRENT_MODIFICATION
        put("purchase", PO + po, Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(), "version", 0,
                "lines", List.of(line(ITEM_X, 1, 1000)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        // version 누락 → 400
        put("purchase", PO + po, Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(),
                "lines", List.of(line(ITEM_X, 1, 1000)))).andExpect(status().isBadRequest());
        // 최신 version으로는 성공
        put("purchase", PO + po, Map.of("supplierId", BOTH_C, "orderDate", TODAY.toString(),
                "version", v1.get("version").asLong(), "lines", List.of(line(ITEM_X, 1, 1000)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.supplierName").value("겸용C"));
    }
}
