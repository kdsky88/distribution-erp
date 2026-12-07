package com.portfolio.erp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return om.readTree(body).get("accessToken").asText();
    }

    private ResultActions call(String method, String url, String token, String json) throws Exception {
        var req = request(org.springframework.http.HttpMethod.valueOf(method), url)
                .header("Authorization", "Bearer " + token);
        if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(req);
    }

    private JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long newItem(String token, String code) throws Exception {
        return json(call("POST", "/api/items", token,
                "{\"code\":\"%s\",\"name\":\"테스트품목\",\"unit\":\"EA\",\"unitPrice\":1000,\"safetyStock\":1}".formatted(code))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    @Test
    void loginIssuesTokenAndMeWorks() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyString())))
                .andExpect(jsonPath("$.user.username").value("admin"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"));

        call("GET", "/api/auth/me", login("staff", "staff1234"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STAFF"));
    }

    @Test
    void authErrorsUseContractFormat() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/items"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        call("POST", "/api/items", login("staff", "staff1234"),
                "{\"code\":\"X\",\"name\":\"x\",\"unit\":\"EA\",\"unitPrice\":1,\"safetyStock\":1}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void outBeyondStockIs400InsufficientStock() throws Exception {
        String token = login("admin", "admin1234");
        long itemId = newItem(token, "T-OUT");
        call("POST", "/api/stock/movements", token, "{\"itemId\":%d,\"type\":\"IN\",\"quantity\":5}".formatted(itemId))
                .andExpect(status().isCreated());

        call("POST", "/api/stock/movements", token, "{\"itemId\":%d,\"type\":\"OUT\",\"quantity\":6}".formatted(itemId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        call("GET", "/api/items/" + itemId, token, null).andExpect(jsonPath("$.currentStock").value(5));
    }

    @Test
    void orderLifecycleDeductsStockAndRejectsInvalidTransition() throws Exception {
        String admin = login("admin", "admin1234");
        String staff = login("staff", "staff1234");
        long itemId = newItem(admin, "T-ORD");
        call("POST", "/api/stock/movements", staff, "{\"itemId\":%d,\"type\":\"IN\",\"quantity\":10}".formatted(itemId))
                .andExpect(status().isCreated());
        long partnerId = json(call("GET", "/api/partners?type=CUSTOMER", staff, null)).get("content").get(0).get("id").asLong();

        JsonNode order = json(call("POST", "/api/orders", staff,
                "{\"partnerId\":%d,\"orderDate\":\"2026-12-07\",\"lines\":[{\"itemId\":%d,\"quantity\":3,\"unitPrice\":1000}]}"
                        .formatted(partnerId, itemId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.orderNo", startsWith("SO-20261207-")))
                .andExpect(jsonPath("$.totalAmount").value(3000))
                .andExpect(jsonPath("$.lines[0].amount").value(3000)));
        long id = order.get("id").asLong();

        // DRAFT에서 바로 출고 불가
        call("POST", "/api/orders/" + id + "/ship", staff, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        call("POST", "/api/orders/" + id + "/confirm", staff, null).andExpect(jsonPath("$.status").value("CONFIRMED"));
        call("POST", "/api/orders/" + id + "/ship", staff, null).andExpect(jsonPath("$.status").value("SHIPPED"));
        call("GET", "/api/items/" + itemId, staff, null).andExpect(jsonPath("$.currentStock").value(7));
        call("GET", "/api/stock/movements?itemId=" + itemId + "&type=OUT", staff, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantity").value(3));

        call("POST", "/api/orders/" + id + "/cancel", staff, null).andExpect(status().isConflict());
        call("POST", "/api/orders/" + id + "/ship", staff, null).andExpect(status().isConflict());

        // 이력 있는 품목 삭제 불가
        call("DELETE", "/api/items/" + itemId, admin, null).andExpect(status().isConflict());
    }

    @Test
    void shipWithInsufficientStockIs400AndRollsBack() throws Exception {
        String token = login("admin", "admin1234");
        long itemId = newItem(token, "T-SHIP");
        long partnerId = json(call("GET", "/api/partners?type=CUSTOMER", token, null)).get("content").get(0).get("id").asLong();
        long id = json(call("POST", "/api/orders", token,
                "{\"partnerId\":%d,\"orderDate\":\"2026-12-07\",\"lines\":[{\"itemId\":%d,\"quantity\":1,\"unitPrice\":1000}]}"
                        .formatted(partnerId, itemId))).get("id").asLong();
        call("POST", "/api/orders/" + id + "/confirm", token, null).andExpect(status().isOk());
        call("POST", "/api/orders/" + id + "/ship", token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
    }

    @Test
    void dashboardSummaryHasSeedData() throws Exception {
        call("GET", "/api/dashboard/summary", login("staff", "staff1234"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(greaterThanOrEqualTo(10)))
                .andExpect(jsonPath("$.partnerCount").value(greaterThanOrEqualTo(6)))
                .andExpect(jsonPath("$.lowStockItems", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.monthlySales", hasSize(6)))
                .andExpect(jsonPath("$.monthlySales[5].amount").value(greaterThan(0)))
                .andExpect(jsonPath("$.orderStatusCounts.SHIPPED").value(7));
    }

    @Test
    void validationErrorUsesContractFormat() throws Exception {
        call("POST", "/api/items", login("admin", "admin1234"), "{\"code\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", containsString("code")));
    }
}
