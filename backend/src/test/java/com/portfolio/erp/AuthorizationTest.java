package com.portfolio.erp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 04 계약 "권한" 열 ↔ @PreAuthorize 1:1 검증. 허용 역할은 403이 아니어야 하고(400/404/409 등은 무방),
 * 그 외 역할은 403 FORBIDDEN 이어야 한다. 본문은 검증을 통과하도록 유효한 형태로 보낸다.
 */
class AuthorizationTest extends IntegrationTest {

    private static final List<String> ROLES = List.of("admin", "purchase", "sales", "warehouse");
    private static final Set<String> A = Set.of("admin"), AP = Set.of("admin", "purchase"),
            AS = Set.of("admin", "sales"), AW = Set.of("admin", "warehouse"), ALL = Set.copyOf(ROLES);

    record Endpoint(HttpMethod method, String url, Object body, Set<String> allowed) {
        @Override
        public String toString() {
            return method + " " + url;
        }
    }

    static Stream<Arguments> matrix() {
        String today = TODAY.toString();
        Map<String, Object> item = Map.of("code", "NEW", "name", "n", "unit", "EA", "purchasePrice", 1, "salesPrice", 1, "safetyStock", 0);
        Map<String, Object> partner = Map.of("name", "p", "type", "SUPPLIER", "businessNo", "999-99-99999");
        Map<String, Object> warehouse = Map.of("code", "WH-NEW", "name", "w");
        Map<String, Object> order = Map.of("supplierId", SUPPLIER_A, "customerId", CUSTOMER_B, "orderDate", today, "version", 0,
                "lines", List.of(line(ITEM_X, 1, 100)));
        List<Endpoint> endpoints = List.of(
                new Endpoint(HttpMethod.GET, "/api/users", null, A),
                new Endpoint(HttpMethod.POST, "/api/users", Map.of("username", "u1", "password", "pw1234", "name", "n", "role", "SALES"), A),
                new Endpoint(HttpMethod.PUT, "/api/users/3", Map.of("name", "n", "role", "SALES", "active", true), A),
                new Endpoint(HttpMethod.POST, "/api/items", item, A),
                new Endpoint(HttpMethod.PUT, "/api/items/1", item, A),
                new Endpoint(HttpMethod.POST, "/api/partners", partner, A),
                new Endpoint(HttpMethod.PUT, "/api/partners/1", partner, A),
                new Endpoint(HttpMethod.POST, "/api/warehouses", warehouse, A),
                new Endpoint(HttpMethod.PUT, "/api/warehouses/1", warehouse, A),
                new Endpoint(HttpMethod.POST, "/api/stock-transfers", Map.of("fromWarehouseId", MAIN, "toWarehouseId", BUSAN,
                        "transferDate", today, "lines", List.of(Map.of("itemId", ITEM_X, "quantity", 1))), AW),
                new Endpoint(HttpMethod.POST, "/api/stock-adjustments", Map.of("warehouseId", MAIN, "reason", "r",
                        "lines", List.of(Map.of("itemId", ITEM_X, "countedQuantity", 1))), AW),
                new Endpoint(HttpMethod.POST, "/api/purchase-orders", order, AP),
                new Endpoint(HttpMethod.PUT, "/api/purchase-orders/99", order, AP),
                new Endpoint(HttpMethod.POST, "/api/purchase-orders/99/confirm", null, AP),
                new Endpoint(HttpMethod.POST, "/api/purchase-orders/99/cancel", null, AP),
                new Endpoint(HttpMethod.POST, "/api/purchase-orders/99/close", null, AP),
                new Endpoint(HttpMethod.POST, "/api/purchase-orders/99/receipts", Map.of("warehouseId", MAIN, "receiptDate", today,
                        "lines", List.of(Map.of("purchaseOrderLineId", 1, "quantity", 1))), AW),
                new Endpoint(HttpMethod.POST, "/api/sales-orders", order, AS),
                new Endpoint(HttpMethod.PUT, "/api/sales-orders/99", order, AS),
                new Endpoint(HttpMethod.POST, "/api/sales-orders/99/confirm", null, AS),
                new Endpoint(HttpMethod.POST, "/api/sales-orders/99/cancel", null, AS),
                new Endpoint(HttpMethod.POST, "/api/sales-orders/99/close", null, AS),
                new Endpoint(HttpMethod.POST, "/api/sales-orders/99/shipments", Map.of("warehouseId", MAIN, "shipmentDate", today,
                        "lines", List.of(Map.of("salesOrderLineId", 1, "quantity", 1))), AW),
                new Endpoint(HttpMethod.GET, "/api/audit-logs", null, A),
                // v2 반품 (07 §1.3, §5.1)
                new Endpoint(HttpMethod.POST, "/api/shipments/99/returns", Map.of("warehouseId", MAIN, "returnDate", today,
                        "reason", "r", "lines", List.of(Map.of("shipmentLineId", 1, "quantity", 1))), AW),
                new Endpoint(HttpMethod.POST, "/api/goods-receipts/99/returns", Map.of("warehouseId", MAIN, "returnDate", today,
                        "reason", "r", "lines", List.of(Map.of("goodsReceiptLineId", 1, "quantity", 1))), AW),
                new Endpoint(HttpMethod.GET, "/api/sales-returns", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/sales-returns/99", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/purchase-returns", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/purchase-returns/99", null, ALL),
                // ALL: 조회 계열
                new Endpoint(HttpMethod.GET, "/api/auth/me", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/items", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/partners?type=SUPPLIER", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/warehouses", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/stocks", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/stock-ledger", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/stock-transfers", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/stock-adjustments", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/purchase-orders", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/goods-receipts", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/sales-orders", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/shipments", null, ALL),
                new Endpoint(HttpMethod.GET, "/api/dashboard/summary", null, ALL));
        return endpoints.stream().flatMap(e -> ROLES.stream().map(r -> Arguments.of(e, r)));
    }

    @ParameterizedTest(name = "{0} as {1}")
    @MethodSource("matrix")
    void roleMatrix(Endpoint e, String role) throws Exception {
        int code = call(role, e.method(), e.url(), e.body()).andReturn().getResponse().getStatus();
        if (e.allowed().contains(role)) {
            assertThat(code).as("%s as %s", e, role).isNotIn(401, 403, 500);
            // 존재하지 않는 id(99)가 아닌 조회는 200이어야 한다 — 경로 오타(404)를 권한 통과로 오인하지 않게
            if (e.method() == HttpMethod.GET && !e.url().contains("/99")) assertThat(code).as("%s as %s", e, role).isEqualTo(200);
        } else {
            call(role, e.method(), e.url(), e.body()).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test
    void missingOrInvalidTokenIs401InContractFormat() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/items")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401)).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/items").header("Authorization", "Bearer not-a-jwt")).andExpect(status().isUnauthorized());
    }
}
