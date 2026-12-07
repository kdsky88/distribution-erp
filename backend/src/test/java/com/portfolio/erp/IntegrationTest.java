package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR-13: Testcontainers PostgreSQL(싱글톤) + MockMvc. 격리는 매 테스트 전 TRUNCATE (롤백 방식은 멀티스레드 테스트와 안 맞음).
 * 모든 테스트 끝에 재고 불변식을 SQL로 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    // 픽스처 ID (RESTART IDENTITY로 매번 동일)
    protected static final long MAIN = 1, BUSAN = 2, CLOSED_WH = 3;
    protected static final long SUPPLIER_A = 1, CUSTOMER_B = 2, BOTH_C = 3, INACTIVE_SUPPLIER = 4;
    protected static final long ITEM_X = 1, ITEM_Y = 2, INACTIVE_ITEM = 3;
    protected static final LocalDate TODAY = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));

    private static final String PASSWORD = "pw1234";
    private static final String HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper om;
    @Autowired protected JdbcTemplate jdbc;

    @BeforeEach
    void resetDatabase() {
        jdbc.execute("""
                TRUNCATE users, audit_logs, items, partners, warehouses, stocks, stock_ledger,
                  purchase_orders, purchase_order_lines, goods_receipts, goods_receipt_lines,
                  sales_orders, sales_order_lines, shipments, shipment_lines,
                  stock_transfers, stock_transfer_lines, stock_adjustments, stock_adjustment_lines,
                  sales_returns, sales_return_lines, purchase_returns, purchase_return_lines,
                  document_sequences RESTART IDENTITY CASCADE""");
        for (String[] u : new String[][]{{"admin", "ADMIN"}, {"purchase", "PURCHASE"}, {"sales", "SALES"}, {"warehouse", "WAREHOUSE"}}) {
            jdbc.update("INSERT INTO users (username, password_hash, name, role) VALUES (?, ?, ?, ?)", u[0], HASH, u[0], u[1]);
        }
        jdbc.update("INSERT INTO warehouses (code, name, active) VALUES ('WH-MAIN', '메인창고', true), ('WH-BUSAN', '부산창고', true), ('WH-OLD', '폐쇄창고', false)");
        jdbc.update("""
                INSERT INTO partners (name, type, business_no, active) VALUES
                  ('공급사A', 'SUPPLIER', '100-00-00001', true), ('고객B', 'CUSTOMER', '100-00-00002', true),
                  ('겸용C', 'BOTH', '100-00-00003', true), ('휴면공급사', 'SUPPLIER', '100-00-00004', false)""");
        jdbc.update("""
                INSERT INTO items (code, name, unit, purchase_price, sales_price, safety_stock, active) VALUES
                  ('X', '품목X', 'EA', 1000, 1500, 10, true), ('Y', '품목Y', 'EA', 2000, 3000, 5, true),
                  ('Z', '단종품', 'EA', 500, 700, 0, false)""");
    }

    /**
     * 02-process §9 불변식: 재고 = Σ 이력, 재고 ≥ 0, balance_after = 누적합, 0 ≤ 처리완료 ≤ 주문수량.
     * 07 §2.6: (4) 0 ≤ 반품수량 ≤ 처리수량, (5) 조정이 없는 시나리오에서 가용재고 ≥ 0.
     */
    @AfterEach
    protected void assertStockInvariants() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM stocks s
                FULL JOIN (SELECT item_id, warehouse_id, SUM(quantity_change) q FROM stock_ledger GROUP BY 1, 2) l
                  USING (item_id, warehouse_id)
                WHERE COALESCE(s.quantity, 0) <> COALESCE(l.q, 0)""", Long.class)).as("재고 = Σ 이력").isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM stocks WHERE quantity < 0", Long.class)).as("재고 ≥ 0").isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM (SELECT balance_after,
                  SUM(quantity_change) OVER (PARTITION BY item_id, warehouse_id ORDER BY id) run FROM stock_ledger) t
                WHERE balance_after <> run""", Long.class)).as("balance_after = 누적합").isZero();
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM purchase_order_lines WHERE received_quantity NOT BETWEEN 0 AND quantity)
                     + (SELECT count(*) FROM sales_order_lines WHERE shipped_quantity NOT BETWEEN 0 AND quantity)""",
                Long.class)).as("0 ≤ 처리완료 ≤ 주문수량").isZero();
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM shipment_lines WHERE returned_quantity NOT BETWEEN 0 AND quantity)
                     + (SELECT count(*) FROM goods_receipt_lines WHERE returned_quantity NOT BETWEEN 0 AND quantity)""",
                Long.class)).as("0 ≤ 반품수량 ≤ 처리수량").isZero();
        if (jdbc.queryForObject("SELECT count(*) FROM stock_adjustments", Long.class) == 0) {
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM items i
                    WHERE COALESCE((SELECT SUM(quantity) FROM stocks WHERE item_id = i.id), 0)
                        - COALESCE((SELECT SUM(l.quantity - l.shipped_quantity) FROM sales_order_lines l
                                    JOIN sales_orders o ON o.id = l.sales_order_id
                                    WHERE l.item_id = i.id AND o.status IN ('CONFIRMED', 'PARTIAL')), 0) < 0""",
                    Long.class)).as("가용재고 ≥ 0 (조정 없음)").isZero();
        }
    }

    // ---------- HTTP helpers ----------

    protected String token(String username) {
        return TOKENS.computeIfAbsent(username, u -> {
            try {
                MvcResult r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(u, PASSWORD)))
                        .andExpect(status().isOk()).andReturn();
                return om.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    protected ResultActions call(String user, HttpMethod method, String url, Object body) throws Exception {
        MockHttpServletRequestBuilder req = request(method, url);
        if (user != null) req.header("Authorization", "Bearer " + token(user));
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        return mvc.perform(req);
    }

    protected ResultActions get(String user, String url) throws Exception {
        return call(user, HttpMethod.GET, url, null);
    }

    protected ResultActions post(String user, String url, Object body) throws Exception {
        return call(user, HttpMethod.POST, url, body);
    }

    protected ResultActions put(String user, String url, Object body) throws Exception {
        return call(user, HttpMethod.PUT, url, body);
    }

    protected JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    // ---------- 업무 helpers ----------

    protected static Map<String, Object> line(long itemId, int qty, long unitPrice) {
        return Map.of("itemId", itemId, "quantity", qty, "unitPrice", unitPrice);
    }

    protected long createPo(long supplierId, List<Map<String, Object>> lines) throws Exception {
        return json(post("purchase", "/api/purchase-orders",
                Map.of("supplierId", supplierId, "orderDate", TODAY.toString(), "lines", lines))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    protected long confirmedPo(long itemId, int qty) throws Exception {
        long id = createPo(SUPPLIER_A, List.of(line(itemId, qty, 1000)));
        post("purchase", "/api/purchase-orders/" + id + "/confirm", null).andExpect(status().isOk());
        return id;
    }

    protected long firstLineId(String path) throws Exception {
        return json(get("admin", path)).get("lines").get(0).get("id").asLong();
    }

    protected ResultActions receive(long poId, long warehouseId, int qty) throws Exception {
        long lineId = firstLineId("/api/purchase-orders/" + poId);
        return post("warehouse", "/api/purchase-orders/" + poId + "/receipts", Map.of("warehouseId", warehouseId,
                "receiptDate", TODAY.toString(), "lines", List.of(Map.of("purchaseOrderLineId", lineId, "quantity", qty))));
    }

    /** 발주→확정→입고로 재고를 만든다 (재고는 4경로로만 바뀌므로 테스트도 그 경로를 쓴다). */
    protected void stockIn(long itemId, long warehouseId, int qty) throws Exception {
        receive(confirmedPo(itemId, qty), warehouseId, qty).andExpect(status().isCreated());
    }

    protected long createSo(long customerId, List<Map<String, Object>> lines) throws Exception {
        return json(post("sales", "/api/sales-orders",
                Map.of("customerId", customerId, "orderDate", TODAY.toString(), "lines", lines))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    protected long confirmedSo(long itemId, int qty) throws Exception {
        long id = createSo(CUSTOMER_B, List.of(line(itemId, qty, 1500)));
        post("sales", "/api/sales-orders/" + id + "/confirm", null).andExpect(status().isOk());
        return id;
    }

    protected ResultActions ship(long soId, long warehouseId, int qty) throws Exception {
        long lineId = firstLineId("/api/sales-orders/" + soId);
        return post("warehouse", "/api/sales-orders/" + soId + "/shipments", Map.of("warehouseId", warehouseId,
                "shipmentDate", TODAY.toString(), "lines", List.of(Map.of("salesOrderLineId", lineId, "quantity", qty))));
    }

    protected int stock(long itemId, long warehouseId) {
        List<Integer> q = jdbc.queryForList("SELECT quantity FROM stocks WHERE item_id = ? AND warehouse_id = ?",
                Integer.class, itemId, warehouseId);
        return q.isEmpty() ? 0 : q.get(0);
    }

    protected int available(long itemId) throws Exception {
        return json(get("admin", "/api/items/" + itemId)).get("availableStock").asInt();
    }

    protected String orderStatus(String path) throws Exception {
        return json(get("admin", path)).get("status").asText();
    }
}
