package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 04 계약의 에러 코드·응답 형식·업무 규칙 중 인수 시나리오 밖의 것들. */
class ContractTest extends IntegrationTest {

    @Test
    void loginFailureIs401AndAuditedEvenThoughRequestFails() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login").contentType("application/json").content("{\"username\":\"admin\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        jdbc.update("UPDATE users SET active = false WHERE username = 'sales'");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login").contentType("application/json").content("{\"username\":\"sales\",\"password\":\"pw1234\"}"))
                .andExpect(status().isUnauthorized()); // 비활성도 동일 401
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE action = 'LOGIN_FAILURE' AND user_id IS NULL",
                Long.class)).isEqualTo(2);
        get("admin", "/api/auth/me").andExpect(jsonPath("$.username").value("admin")).andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void validationErrorHasFieldErrorsWithIndexedPath() throws Exception {
        post("purchase", "/api/purchase-orders", Map.of("supplierId", SUPPLIER_A, "orderDate", TODAY.toString(),
                "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 0, "unitPrice", 100))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].quantity"));
        get("admin", "/api/items/999").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void masterDataDuplicatesAndImmutableCode() throws Exception {
        Map<String, Object> item = Map.of("code", "X", "name", "dup", "unit", "EA", "purchasePrice", 1, "salesPrice", 1, "safetyStock", 0);
        post("admin", "/api/items", item).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE"));
        post("admin", "/api/partners", Map.of("name", "p", "type", "CUSTOMER", "businessNo", "100-00-00001"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE"));
        post("admin", "/api/users", Map.of("username", "admin", "password", "pw1234", "name", "n", "role", "ADMIN"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE"));

        // code는 PUT에서 무시, active=false는 DEACTIVATE로 감사 기록
        put("admin", "/api/items/" + ITEM_X, Map.of("code", "CHANGED", "name", "품목X2", "unit", "EA", "purchasePrice", 1,
                "salesPrice", 2, "safetyStock", 3, "active", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("X")).andExpect(jsonPath("$.active").value(false));
        assertThat(jdbc.queryForObject("SELECT action FROM audit_logs WHERE target_type = 'ITEM' ORDER BY id DESC LIMIT 1",
                String.class)).isEqualTo("DEACTIVATE");
    }

    @Test
    void newDocumentsRejectInactiveOrWrongTypeMasterData() throws Exception {
        String today = TODAY.toString();
        post("purchase", "/api/purchase-orders", Map.of("supplierId", INACTIVE_SUPPLIER, "orderDate", today,
                "lines", List.of(line(ITEM_X, 1, 1)))).andExpect(status().isBadRequest());
        post("purchase", "/api/purchase-orders", Map.of("supplierId", CUSTOMER_B, "orderDate", today,
                "lines", List.of(line(ITEM_X, 1, 1)))).andExpect(status().isBadRequest());
        post("purchase", "/api/purchase-orders", Map.of("supplierId", BOTH_C, "orderDate", today,
                "lines", List.of(line(INACTIVE_ITEM, 1, 1)))).andExpect(status().isBadRequest());
        post("purchase", "/api/purchase-orders", Map.of("supplierId", BOTH_C, "orderDate", today,
                "lines", List.of(line(ITEM_X, 1, 1), line(ITEM_X, 2, 1)))).andExpect(status().isBadRequest()); // 품목 중복
        post("sales", "/api/sales-orders", Map.of("customerId", SUPPLIER_A, "orderDate", today,
                "lines", List.of(line(ITEM_X, 1, 1)))).andExpect(status().isBadRequest());
        long po = confirmedPo(ITEM_X, 5);
        receive(po, CLOSED_WH, 1).andExpect(status().isBadRequest()); // 비활성 창고
        post("sales", "/api/sales-orders", Map.of("customerId", BOTH_C, "orderDate", today,
                "lines", List.of(line(ITEM_X, 1, 1)))).andExpect(status().isCreated()); // 겸용은 고객 가능
    }

    @Test
    void partnerTypeFilterIncludesBoth() throws Exception {
        JsonNode suppliers = json(get("sales", "/api/partners?type=SUPPLIER&active=true"));
        assertThat(suppliers.get("content").findValuesAsText("name")).containsExactlyInAnyOrder("공급사A", "겸용C");
        JsonNode customers = json(get("sales", "/api/partners?type=CUSTOMER"));
        assertThat(customers.get("content").findValuesAsText("name")).containsExactlyInAnyOrder("고객B", "겸용C");
        get("sales", "/api/warehouses?active=true").andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void userCannotDeactivateSelfOrDropOwnAdmin() throws Exception {
        put("admin", "/api/users/1", Map.of("name", "a", "role", "ADMIN", "active", false)).andExpect(status().isBadRequest());
        put("admin", "/api/users/1", Map.of("name", "a", "role", "SALES", "active", true)).andExpect(status().isBadRequest());
        put("admin", "/api/users/3", Map.of("name", "s", "role", "SALES", "active", false))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void adjustmentComputesDifferenceAndRejectsZero() throws Exception {
        stockIn(ITEM_X, MAIN, 10);
        post("warehouse", "/api/stock-adjustments", Map.of("warehouseId", MAIN, "reason", "실사",
                "lines", List.of(Map.of("itemId", ITEM_X, "countedQuantity", 10)))).andExpect(status().isBadRequest());
        post("warehouse", "/api/stock-adjustments", Map.of("warehouseId", MAIN, "reason", " ",
                "lines", List.of(Map.of("itemId", ITEM_X, "countedQuantity", 7)))).andExpect(status().isBadRequest());
        post("warehouse", "/api/stock-adjustments", Map.of("warehouseId", MAIN, "reason", "파손",
                "lines", List.of(Map.of("itemId", ITEM_X, "countedQuantity", 7), Map.of("itemId", ITEM_Y, "countedQuantity", 2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustmentNo", startsWith("AJ-")))
                .andExpect(jsonPath("$.lines[0].systemQuantity").value(10))
                .andExpect(jsonPath("$.lines[0].difference").value(-3))
                .andExpect(jsonPath("$.lines[0].quantity").value(-3))
                .andExpect(jsonPath("$.lines[1].difference").value(2));
        assertThat(stock(ITEM_X, MAIN)).isEqualTo(7);
        assertThat(stock(ITEM_Y, MAIN)).isEqualTo(2);
    }

    @Test
    void transferRejectsSameWarehouseAndInsufficientStock() throws Exception {
        stockIn(ITEM_X, MAIN, 5);
        post("warehouse", "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", MAIN, "transferDate",
                TODAY.toString(), "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 1)))).andExpect(status().isBadRequest());
        post("warehouse", "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", BUSAN, "transferDate",
                TODAY.toString(), "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 6))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        assertThat(stock(ITEM_X, BUSAN)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM stock_transfers", Long.class)).isZero(); // 롤백 (번호도)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM document_sequences WHERE doc_type = 'TR'", Long.class)).isZero();
    }

    @Test
    void stockSearchTreatsLikeWildcardsLiterally() throws Exception {
        jdbc.update("INSERT INTO items (code, name, unit, purchase_price, sales_price, safety_stock, active) VALUES "
                + "('P%1', '퍼센트', 'EA', 1, 1, 0, true), ('U_1', '언더바', 'EA', 1, 1, 0, true), ('UX1', '일반', 'EA', 1, 1, 0, true)");
        get("sales", "/api/stocks?keyword=%").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].itemCode").value("P%1"));
        get("sales", "/api/stocks?keyword=u_").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].itemCode").value("U_1"));
    }

    @Test
    void stocksAndDashboard() throws Exception {
        stockIn(ITEM_X, MAIN, 4);   // 안전재고 10 → 미달
        stockIn(ITEM_Y, BUSAN, 50); // 안전재고 5
        long so = confirmedSo(ITEM_Y, 10);
        ship(so, BUSAN, 10).andExpect(status().isCreated());

        get("sales", "/api/stocks?lowStockOnly=true").andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].itemCode").value("X"));
        get("sales", "/api/stocks?warehouseId=" + BUSAN).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].itemCode").value("Y"));
        get("sales", "/api/items?keyword=y").andExpect(jsonPath("$.content[0].totalStock").value(40));

        JsonNode d = json(get("warehouse", "/api/dashboard/summary").andExpect(status().isOk()));
        assertThat(d.get("itemCount").asInt()).isEqualTo(2);      // 활성만
        assertThat(d.get("warehouseCount").asInt()).isEqualTo(2);
        assertThat(d.get("openSalesOrders").asInt()).isZero();     // COMPLETED
        assertThat(d.get("lowStockItems")).hasSize(1);
        assertThat(d.get("monthly")).hasSize(6);
        JsonNode thisMonth = d.get("monthly").get(5);
        assertThat(thisMonth.get("month").asText()).isEqualTo(TODAY.toString().substring(0, 7));
        assertThat(thisMonth.get("purchaseAmount").asLong()).isEqualTo(54 * 1000L); // 입고 수량 × 발주 단가
        assertThat(thisMonth.get("salesAmount").asLong()).isEqualTo(10 * 1500L);     // 출고 수량 × 수주 단가
    }

    @Test
    void timestampsAreSeoulOffset() throws Exception {
        get("admin", "/api/items/" + ITEM_X).andExpect(jsonPath("$.createdAt", endsWith("+09:00")));
    }
}
