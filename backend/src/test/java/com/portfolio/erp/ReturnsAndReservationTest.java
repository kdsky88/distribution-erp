package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 07 §6: 반품·재고 예약 (동시성 2종은 ConcurrencyTest, 권한은 AuthorizationTest). */
class ReturnsAndReservationTest extends IntegrationTest {

    private JsonNode shipAll(long itemId, int qty) throws Exception {
        long so = confirmedSo(itemId, qty);
        return json(ship(so, MAIN, qty).andExpect(status().isCreated()));
    }

    private JsonNode receiveAll(long itemId, int qty) throws Exception {
        long po = confirmedPo(itemId, qty);
        return json(receive(po, MAIN, qty).andExpect(status().isCreated()));
    }

    private Map<String, Object> salesReturnBody(Long warehouseId, long shipmentLineId, int qty, String reason) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("returnDate", TODAY.toString(), "reason", reason,
                "lines", List.of(Map.of("shipmentLineId", shipmentLineId, "quantity", qty))));
        if (warehouseId != null) body.put("warehouseId", warehouseId);
        return body;
    }

    private Map<String, Object> purchaseReturnBody(long receiptLineId, int qty) {
        return Map.of("warehouseId", MAIN, "returnDate", TODAY.toString(), "reason", "불량",
                "lines", List.of(Map.of("goodsReceiptLineId", receiptLineId, "quantity", qty)));
    }

    @Test
    @DisplayName("인수: 출고 10 → 판매반품 3 → 재고 +3, 같은 라인 8개 반품 시도 400")
    void salesReturn() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        JsonNode shipment = shipAll(ITEM_X, 10);
        long shipmentId = shipment.get("id").asLong(), lineId = shipment.get("lines").get(0).get("id").asLong();
        assertThat(shipment.get("lines").get(0).get("returnedQuantity").asInt()).isZero();
        assertThat(stock(ITEM_X, MAIN)).isZero();

        post("warehouse", "/api/shipments/" + shipmentId + "/returns", salesReturnBody(null, lineId, 3, "고객 변심"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.returnNo", startsWith("SR-" + TODAY.toString().replace("-", "") + "-")))
                .andExpect(jsonPath("$.shipmentNo").value(shipment.get("shipmentNo").asText()))
                .andExpect(jsonPath("$.customerName").value("고객B"))
                .andExpect(jsonPath("$.warehouseName").value("메인창고")) // 기본값 = 원 출고 창고
                .andExpect(jsonPath("$.lines[0].quantity").value(3));
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(3);

        post("warehouse", "/api/shipments/" + shipmentId + "/returns", salesReturnBody(null, lineId, 8, "추가"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        get("sales", "/api/shipments/" + shipmentId).andExpect(jsonPath("$.lines[0].returnedQuantity").value(3));
        JsonNode so = json(get("sales", "/api/sales-orders/" + shipment.get("salesOrderId").asLong()));
        assertThat(so.get("status").asText()).isEqualTo("COMPLETED");                     // RT-05: 주문 상태 불변
        assertThat(so.get("lines").get(0).get("processedQuantity").asInt()).isEqualTo(10); // 출고수량 불변
        JsonNode ledger = json(get("admin", "/api/stock-ledger?type=SALES_RETURN")).get("content").get(0);
        assertThat(ledger.get("quantityChange").asInt()).isEqualTo(3);
        assertThat(ledger.get("refType").asText()).isEqualTo("SALES_RETURN");
        assertThat(ledger.get("refNo").asText()).startsWith("SR-");
    }

    @Test
    @DisplayName("인수: 입고 10 → 구매반품 4 → 재고 −4")
    void purchaseReturn() throws Exception {
        JsonNode receipt = receiveAll(ITEM_X, 10);
        long receiptId = receipt.get("id").asLong(), lineId = receipt.get("lines").get(0).get("id").asLong();

        post("warehouse", "/api/goods-receipts/" + receiptId + "/returns", purchaseReturnBody(lineId, 4))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.returnNo", startsWith("PR-")))
                .andExpect(jsonPath("$.goodsReceiptNo").value(receipt.get("receiptNo").asText()))
                .andExpect(jsonPath("$.supplierName").value("공급사A"));
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(6);
        get("purchase", "/api/goods-receipts/" + receiptId).andExpect(jsonPath("$.lines[0].returnedQuantity").value(4));
        assertThat(orderStatus("/api/purchase-orders/" + receipt.get("purchaseOrderId").asLong())).isEqualTo("COMPLETED");
        post("warehouse", "/api/goods-receipts/" + receiptId + "/returns", purchaseReturnBody(lineId, 7))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR")); // 가능 6
        assertThat(json(get("admin", "/api/stock-ledger?type=PURCHASE_RETURN")).get("content").get(0)
                .get("quantityChange").asInt()).isEqualTo(-4);
    }

    @Test
    @DisplayName("구매반품이 예약 재고를 침범: 재고 10, 확정 수주 잔량 8 → 구매반품 3 시도 400 INSUFFICIENT_STOCK")
    void purchaseReturnCannotTakeReservedStock() throws Exception {
        JsonNode receipt = receiveAll(ITEM_X, 10);
        long receiptId = receipt.get("id").asLong(), lineId = receipt.get("lines").get(0).get("id").asLong();
        confirmedSo(ITEM_X, 8);

        post("warehouse", "/api/goods-receipts/" + receiptId + "/returns", purchaseReturnBody(lineId, 3))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value("가용재고가 부족합니다: 품목X(필요 3, 가용 2)"));
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(10);
        get("admin", "/api/goods-receipts/" + receiptId).andExpect(jsonPath("$.lines[0].returnedQuantity").value(0)); // 롤백
        post("warehouse", "/api/goods-receipts/" + receiptId + "/returns", purchaseReturnBody(lineId, 2))
                .andExpect(status().isCreated());
        assertThat(available(ITEM_X)).isZero();
    }

    @Test
    @DisplayName("구매반품: 가용은 충분해도 해당 창고 재고가 부족하면 400 INSUFFICIENT_STOCK")
    void purchaseReturnNeedsWarehouseStock() throws Exception {
        JsonNode receipt = receiveAll(ITEM_X, 10);
        post("warehouse", "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", BUSAN,
                "transferDate", TODAY.toString(), "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 8))))
                .andExpect(status().isCreated());
        post("warehouse", "/api/goods-receipts/" + receipt.get("id").asLong() + "/returns",
                purchaseReturnBody(receipt.get("lines").get(0).get("id").asLong(), 3))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
    }

    @Test
    @DisplayName("확정 시 가용 부족: 재고 10, 확정 수주 잔량 8 → 수량 5 확정 400(메시지), 가용 2 이내는 성공")
    void confirmRequiresAvailableStock() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        confirmedSo(ITEM_X, 8);
        assertThat(available(ITEM_X)).isEqualTo(2);

        long five = createSo(CUSTOMER_B, List.of(line(ITEM_X, 5, 1500)));
        post("sales", "/api/sales-orders/" + five + "/confirm", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value("가용재고가 부족합니다: 품목X(필요 5, 가용 2)"));
        assertThat(orderStatus("/api/sales-orders/" + five)).isEqualTo("DRAFT");
        // 07 §6 표의 "3은 성공"은 RS-03(수량 ≤ 가용)과 모순(가용 2) → 규칙대로 3은 거부, 경계값 2는 성공
        long three = createSo(CUSTOMER_B, List.of(line(ITEM_X, 3, 1500)));
        post("sales", "/api/sales-orders/" + three + "/confirm", null).andExpect(status().isBadRequest());
        long two = createSo(CUSTOMER_B, List.of(line(ITEM_X, 2, 1500)));
        post("sales", "/api/sales-orders/" + two + "/confirm", null).andExpect(status().isOk());
        assertThat(available(ITEM_X)).isZero();
    }

    @Test
    @DisplayName("확정 실패 메시지는 부족한 품목을 모두 나열하고, 하나라도 부족하면 전체 거부")
    void confirmListsEveryShortItem() throws Exception {
        stockIn(ITEM_X, MAIN, 3);
        stockIn(ITEM_Y, MAIN, 1);
        long so = createSo(CUSTOMER_B, List.of(line(ITEM_X, 4, 1500), line(ITEM_Y, 2, 3000)));
        post("sales", "/api/sales-orders/" + so + "/confirm", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("가용재고가 부족합니다: 품목X(필요 4, 가용 3), 품목Y(필요 2, 가용 1)"));
        // 재고 확인 전에 상태부터: 이미 확정된 수주 재확정은 409
        long ok = confirmedSo(ITEM_X, 3);
        post("sales", "/api/sales-orders/" + ok + "/confirm", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    @DisplayName("취소·마감 시 예약 자동 해제: 확정 수주 취소/마감 후 다른 수주 확정 성공")
    void cancelAndCloseReleaseReservation() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        long first = confirmedSo(ITEM_X, 10);
        long second = createSo(CUSTOMER_B, List.of(line(ITEM_X, 10, 1500)));
        post("sales", "/api/sales-orders/" + second + "/confirm", null).andExpect(status().isBadRequest());
        post("sales", "/api/sales-orders/" + first + "/cancel", null).andExpect(status().isOk());
        post("sales", "/api/sales-orders/" + second + "/confirm", null).andExpect(status().isOk()); // 같은 수량 성공

        ship(second, MAIN, 4).andExpect(status().isCreated()); // 재고 6, 잔량(예약) 6
        assertThat(available(ITEM_X)).isZero();
        post("sales", "/api/sales-orders/" + second + "/close", null).andExpect(status().isOk());
        assertThat(available(ITEM_X)).isEqualTo(6);
        confirmedSo(ITEM_X, 6);
    }

    @Test
    @DisplayName("Item·StockRow에 예약/가용 노출, 출고하면 재고와 예약이 같이 줄어 가용 불변")
    void reservedAndAvailableAreExposed() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        long so = confirmedSo(ITEM_X, 7);
        get("sales", "/api/items/" + ITEM_X).andExpect(jsonPath("$.totalStock").value(10))
                .andExpect(jsonPath("$.reservedStock").value(7)).andExpect(jsonPath("$.availableStock").value(3));
        get("sales", "/api/stocks?keyword=X").andExpect(jsonPath("$.content[0].totalQuantity").value(10))
                .andExpect(jsonPath("$.content[0].reservedQuantity").value(7))
                .andExpect(jsonPath("$.content[0].availableQuantity").value(3));
        ship(so, MAIN, 5).andExpect(status().isCreated());
        get("sales", "/api/items?keyword=X").andExpect(jsonPath("$.content[0].totalStock").value(5))
                .andExpect(jsonPath("$.content[0].reservedStock").value(2))
                .andExpect(jsonPath("$.content[0].availableStock").value(3));
    }

    @Test
    @DisplayName("RS-06: 조정은 가용재고와 무관하게 허용되고 가용이 음수가 될 수 있다")
    void adjustmentMayMakeAvailableNegative() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        confirmedSo(ITEM_X, 10);
        post("warehouse", "/api/stock-adjustments", Map.of("warehouseId", MAIN, "reason", "파손",
                "lines", List.of(Map.of("itemId", ITEM_X, "countedQuantity", 6)))).andExpect(status().isCreated());
        get("admin", "/api/stocks?keyword=X").andExpect(jsonPath("$.content[0].availableQuantity").value(-4));
    }

    @Test
    @DisplayName("반품 검증: 다른 활성 창고 허용, 비활성 창고·빈 사유·남의 라인·중복 라인 400")
    void returnValidation() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        JsonNode shipment = shipAll(ITEM_X, 10);
        long id = shipment.get("id").asLong(), lineId = shipment.get("lines").get(0).get("id").asLong();
        String url = "/api/shipments/" + id + "/returns";

        post("warehouse", url, salesReturnBody(CLOSED_WH, lineId, 1, "r")).andExpect(status().isBadRequest());
        post("warehouse", url, salesReturnBody(null, lineId, 1, " ")).andExpect(status().isBadRequest());
        post("warehouse", url, salesReturnBody(null, 999, 1, "r")).andExpect(status().isBadRequest());
        post("warehouse", url, salesReturnBody(null, lineId, 0, "r")).andExpect(status().isBadRequest());
        post("warehouse", url, Map.of("returnDate", TODAY.toString(), "reason", "r", "lines", List.of(
                Map.of("shipmentLineId", lineId, "quantity", 1), Map.of("shipmentLineId", lineId, "quantity", 1))))
                .andExpect(status().isBadRequest());
        post("warehouse", "/api/shipments/999/returns", salesReturnBody(null, lineId, 1, "r")).andExpect(status().isNotFound());

        post("warehouse", url, salesReturnBody(BUSAN, lineId, 2, "부산으로 회수")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.warehouseName").value("부산창고"));
        assertThat(stock(ITEM_X, BUSAN)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sales_returns", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("반품 목록·상세 필터, 감사 로그 CREATE")
    void returnListsAndAudit() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        JsonNode shipment = shipAll(ITEM_X, 5);
        JsonNode receipt = receiveAll(ITEM_Y, 5);
        long sr = json(post("warehouse", "/api/shipments/" + shipment.get("id").asLong() + "/returns",
                salesReturnBody(null, shipment.get("lines").get(0).get("id").asLong(), 1, "r"))).get("id").asLong();
        long pr = json(post("warehouse", "/api/goods-receipts/" + receipt.get("id").asLong() + "/returns",
                purchaseReturnBody(receipt.get("lines").get(0).get("id").asLong(), 1))).get("id").asLong();

        get("sales", "/api/sales-returns?keyword=고객B&customerId=" + CUSTOMER_B + "&from=" + TODAY + "&to=" + TODAY)
                .andExpect(jsonPath("$.totalElements").value(1));
        get("sales", "/api/sales-returns?keyword=" + shipment.get("shipmentNo").asText()).andExpect(jsonPath("$.totalElements").value(1));
        get("sales", "/api/sales-returns?customerId=" + BOTH_C).andExpect(jsonPath("$.totalElements").value(0));
        get("sales", "/api/sales-returns/" + sr).andExpect(jsonPath("$.salesOrderNo", startsWith("SO-")));
        get("purchase", "/api/purchase-returns?supplierId=" + SUPPLIER_A + "&warehouseId=" + MAIN)
                .andExpect(jsonPath("$.totalElements").value(1));
        get("purchase", "/api/purchase-returns/" + pr).andExpect(jsonPath("$.purchaseOrderNo", startsWith("PO-")));
        get("purchase", "/api/purchase-returns/999").andExpect(status().isNotFound());

        assertThat(jdbc.queryForList("SELECT target_type FROM audit_logs WHERE action = 'CREATE' AND target_type LIKE '%RETURN'",
                String.class)).containsExactlyInAnyOrder("SALES_RETURN", "PURCHASE_RETURN");
    }

    @Test
    @DisplayName("대시보드 순액: 매입 = 입고 − 구매반품, 매출 = 출고 − 판매반품 (원 주문 단가)")
    void dashboardShowsNetAmounts() throws Exception {
        JsonNode receipt = receiveAll(ITEM_X, 10);             // 매입 10 × 1000
        JsonNode shipment = shipAll(ITEM_X, 6);                // 매출 6 × 1500
        post("warehouse", "/api/goods-receipts/" + receipt.get("id").asLong() + "/returns",
                purchaseReturnBody(receipt.get("lines").get(0).get("id").asLong(), 4)).andExpect(status().isCreated());
        post("warehouse", "/api/shipments/" + shipment.get("id").asLong() + "/returns",
                salesReturnBody(null, shipment.get("lines").get(0).get("id").asLong(), 2, "r")).andExpect(status().isCreated());

        JsonNode month = json(get("sales", "/api/dashboard/summary")).get("monthly").get(5);
        assertThat(month.get("purchaseAmount").asLong()).isEqualTo((10 - 4) * 1000L);
        assertThat(month.get("salesAmount").asLong()).isEqualTo((6 - 2) * 1500L);
    }
}
