package com.foodsupply.module.settlement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 月结统计。口径是"已收货 + 收货时间在当月"，所以造数据必须把整条链路走完，
 * 只建单不收货不能算进去。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SettlementTest {

    private static final BigDecimal PORK_AMOUNT = new BigDecimal("325.00");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String tokenOf(String username, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String adminToken() throws Exception {
        return tokenOf("admin", "admin123");
    }

    private String buyerToken() throws Exception {
        return tokenOf("buyer01", "buyer123");
    }

    private String supplierToken() throws Exception {
        return tokenOf("supplier01", "supplier123");
    }

    private long porkId() throws Exception {
        String response = mockMvc.perform(get("/api/products")
                        .param("keyword", "五花肉")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("records").get(0).path("id").asLong();
    }

    /** 建一张五花肉 10 斤的计划并发送，返回子单 id */
    private long sendPorkOrder() throws Exception {
        String planBody = objectMapper.writeValueAsString(Map.of(
                "items", List.of(Map.of("productId", porkId(), "quantity", 10))));

        String created = mockMvc.perform(post("/api/plans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planBody)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long planId = objectMapper.readTree(created).path("data").asLong();

        String sent = mockMvc.perform(post("/api/plans/" + planId + "/send")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(sent).path("data").path("orders").get(0).path("id").asLong();
    }

    /** 一路推到已收货，钱在收货那一步才落进月结 */
    private long receivedPorkOrder() throws Exception {
        long orderId = sendPorkOrder();
        String supplier = supplierToken();
        String buyer = buyerToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk());
        return orderId;
    }

    private JsonNode monthly(String month, String token) throws Exception {
        var request = get("/api/settlements/monthly").header("Authorization", "Bearer " + token);
        if (month != null) {
            request = request.param("month", month);
        }
        String response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode daily(String date, String token) throws Exception {
        var request = get("/api/settlements/daily").header("Authorization", "Bearer " + token);
        if (date != null) {
            request = request.param("date", date);
        }
        String response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data");
    }

    /** 在按供货商 / 按商品的数组里找某一行，找不到返回 null */
    private JsonNode rowOf(JsonNode array, String field, String value) {
        for (JsonNode node : array) {
            if (value.equals(node.path(field).asText())) {
                return node;
            }
        }
        return null;
    }

    private BigDecimal amountOfSupplier(JsonNode data, String supplierName) {
        JsonNode row = rowOf(data.path("bySupplier"), "supplierName", supplierName);
        return row == null ? BigDecimal.ZERO : row.path("totalAmount").decimalValue();
    }

    @Test
    @DisplayName("管理员查当月：单数、总额、按供货商、按商品都对得上")
    void adminSeesMonthlySettlement() throws Exception {
        String month = YearMonth.now().toString();
        JsonNode before = monthly(month, adminToken());
        int countBefore = before.path("orderCount").asInt();
        BigDecimal amountBefore = before.path("totalAmount").decimalValue();
        BigDecimal supplierBefore = amountOfSupplier(before, "鲜丰食品有限公司");

        receivedPorkOrder();

        JsonNode after = monthly(month, adminToken());
        assertEquals(countBefore + 1, after.path("orderCount").asInt(), "单数应加一");
        assertEquals(0, amountBefore.add(PORK_AMOUNT).compareTo(after.path("totalAmount").decimalValue()),
                "总额应多出 325");
        assertEquals(0, supplierBefore.add(PORK_AMOUNT)
                        .compareTo(amountOfSupplier(after, "鲜丰食品有限公司")),
                "鲜丰那一家应多出 325");

        JsonNode pork = rowOf(after.path("byProduct"), "productName", "五花肉");
        assertNotNull(pork, "按商品里应出现五花肉");
        assertEquals("斤", pork.path("unit").asText());
        assertTrue(pork.path("totalQuantity").decimalValue().compareTo(new BigDecimal("10")) >= 0,
                "至少要含这 10 斤");
        assertTrue(pork.path("totalAmount").decimalValue().compareTo(PORK_AMOUNT) >= 0);
    }

    @Test
    @DisplayName("不传月份时默认统计当月")
    void defaultMonthIsCurrent() throws Exception {
        receivedPorkOrder();
        String admin = adminToken();

        JsonNode implicit = monthly(null, admin);
        JsonNode explicit = monthly(YearMonth.now().toString(), admin);

        assertEquals(YearMonth.now().toString(), implicit.path("month").asText());
        assertEquals(explicit.path("orderCount").asInt(), implicit.path("orderCount").asInt());
        assertEquals(0, explicit.path("totalAmount").decimalValue()
                .compareTo(implicit.path("totalAmount").decimalValue()));
    }

    @Test
    @DisplayName("供货商只统计自己名下，别家的金额不出现")
    void supplierSeesOwnOnly() throws Exception {
        receivedPorkOrder();

        JsonNode data = monthly(YearMonth.now().toString(), supplierToken());
        // 演示期间可能又收过别家的单，这里只断言"汇总里只有鲜丰一行"，
        // 不写死具体商品名，免得库里的数据一变就挂
        assertEquals(1, data.path("bySupplier").size(), "鲜丰只会有一行");
        assertEquals("鲜丰食品有限公司", data.path("bySupplier").get(0).path("supplierName").asText());
        assertTrue(data.path("byProduct").size() >= 1);
        assertTrue(data.path("byCategory").size() >= 1);
    }

    @Test
    @DisplayName("按日结算只算当天的单，金额和单数都对得上")
    void dailyCountsOnlyThatDay() throws Exception {
        receivedPorkOrder();

        JsonNode today = daily(LocalDate.now().toString(), adminToken());
        assertEquals(LocalDate.now().toString(), today.path("date").asText());
        assertTrue(today.path("orderCount").asInt() >= 1);
        assertTrue(today.path("totalAmount").decimalValue()
                .compareTo(new BigDecimal("325.00")) >= 0);
        assertTrue(today.path("byCategory").size() >= 1);

        // 前一天不该把今天的单算进去
        JsonNode yesterday = daily(LocalDate.now().minusDays(1).toString(), adminToken());
        assertTrue(yesterday.path("totalAmount").decimalValue()
                .compareTo(today.path("totalAmount").decimalValue()) < 0);
    }

    @Test
    @DisplayName("按日查询的日期格式不对返回 400")
    void dailyRejectsBadDate() throws Exception {
        mockMvc.perform(get("/api/settlements/daily")
                        .param("date", "2026/12/14")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("供货商传别家的 supplierId 会被忽略，仍只看到自己的")
    void supplierCannotWidenScopeByParam() throws Exception {
        receivedPorkOrder();

        String response = mockMvc.perform(get("/api/settlements/monthly")
                        .param("month", YearMonth.now().toString())
                        .param("supplierId", "2")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode bySupplier = objectMapper.readTree(response).path("data").path("bySupplier");
        assertEquals(1, bySupplier.size());
        assertEquals("鲜丰食品有限公司", bySupplier.get(0).path("supplierName").asText());
    }

    @Test
    @DisplayName("采购员看全部门，不只看自己计划下的")
    void purchaserSeesWholeDepartment() throws Exception {
        receivedPorkOrder();

        JsonNode data = monthly(YearMonth.now().toString(), buyerToken());
        JsonNode fresh = rowOf(data.path("bySupplier"), "supplierName", "鲜丰食品有限公司");
        assertNotNull(fresh, "采购员应能看到这笔支出");
        assertTrue(data.path("orderCount").asInt() >= 1);
    }

    @Test
    @DisplayName("只发送未收货的单不计入月结")
    void sentButNotReceivedIsExcluded() throws Exception {
        String month = YearMonth.now().toString();
        int countBefore = monthly(month, adminToken()).path("orderCount").asInt();

        sendPorkOrder();

        assertEquals(countBefore, monthly(month, adminToken()).path("orderCount").asInt(),
                "未收货的单不该出现在月结里");
    }

    @Test
    @DisplayName("没有数据的月份返回 0 和空数组")
    void emptyMonthReturnsZero() throws Exception {
        JsonNode data = monthly("2000-01", adminToken());
        assertEquals("2000-01", data.path("month").asText());
        assertEquals(0, data.path("orderCount").asInt());
        assertEquals(0, BigDecimal.ZERO.compareTo(data.path("totalAmount").decimalValue()));
        assertEquals(0, data.path("bySupplier").size());
        assertEquals(0, data.path("byProduct").size());
    }

    @Test
    @DisplayName("月份格式不对返回 400")
    void invalidMonthRejected() throws Exception {
        String admin = adminToken();
        mockMvc.perform(get("/api/settlements/monthly")
                        .param("month", "2026-13")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("月份格式应为 yyyy-MM，例如 2026-11"));

        mockMvc.perform(get("/api/settlements/monthly")
                        .param("month", "去年十一月")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("未登录不能查月结")
    void anonymousRejected() throws Exception {
        mockMvc.perform(get("/api/settlements/monthly"))
                .andExpect(status().isUnauthorized());
    }
}
