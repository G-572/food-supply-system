package com.foodsupply.module.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 子单查询。重点是数据范围：同一批单，三种角色看到的条数不一样。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 断言里的 total 是绝对值，所以先把业务表清空再让用例自己造数据。
     * 整个类在事务里跑，删掉的东西随回滚恢复，不会动到库里的演示数据。
     */
    @BeforeEach
    void cleanBusinessData() {
        jdbcTemplate.update("DELETE FROM purchase_order_item");
        jdbcTemplate.update("DELETE FROM purchase_order");
        jdbcTemplate.update("DELETE FROM purchase_plan_item");
        jdbcTemplate.update("DELETE FROM purchase_plan");
    }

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

    private long productId(String keyword) throws Exception {
        String response = mockMvc.perform(get("/api/products")
                        .param("keyword", keyword)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("records").get(0).path("id").asLong();
    }

    /** 五花肉属鲜丰、土豆属绿源，建一张跨两家的计划发出去，返回拆出来的子单 id */
    private List<Long> sendCrossSupplierPlan() throws Exception {
        String planBody = objectMapper.writeValueAsString(Map.of(
                "planDate", "2026-11-30",
                "items", List.of(
                        Map.of("productId", productId("五花肉"), "quantity", 10),
                        Map.of("productId", productId("土豆"), "quantity", 50))));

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

        List<Long> ids = new ArrayList<>();
        objectMapper.readTree(sent).path("data").path("orders")
                .forEach(o -> ids.add(o.path("id").asLong()));
        return ids;
    }

    @Test
    @DisplayName("管理员能看到所有子单，列表带计划号和供货商名")
    void adminSeesAll() throws Exception {
        sendCrossSupplierPlan();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records[0].orderNo").isNotEmpty())
                .andExpect(jsonPath("$.data.records[0].planNo").isNotEmpty())
                .andExpect(jsonPath("$.data.records[0].supplierName").isNotEmpty())
                .andExpect(jsonPath("$.data.records[0].items").doesNotExist());
    }

    @Test
    @DisplayName("供货商只看到自己名下的单")
    void supplierSeesOwnOnly() throws Exception {
        sendCrossSupplierPlan();

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + tokenOf("supplier01", "supplier123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].supplierName").value("鲜丰食品有限公司"));
    }

    @Test
    @DisplayName("供货商传别人的 supplierId 也没用，范围按登录账号锁死")
    void supplierCannotWidenScope() throws Exception {
        sendCrossSupplierPlan();
        String admin = adminToken();

        // 先查出绿源那单的 supplierId
        String all = mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + admin))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long otherSupplierId = objectMapper.readTree(all).path("data").path("records").get(0)
                .path("supplierId").asLong();

        mockMvc.perform(get("/api/orders")
                        .param("supplierId", String.valueOf(otherSupplierId))
                        .header("Authorization", "Bearer " + tokenOf("supplier01", "supplier123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].supplierName").value("鲜丰食品有限公司"));
    }

    @Test
    @DisplayName("采购员看到自己计划拆出来的两张单")
    void purchaserSeesOwnPlans() throws Exception {
        sendCrossSupplierPlan();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    @DisplayName("另一个采购员看不到别人的单")
    void otherPurchaserSeesNothing() throws Exception {
        sendCrossSupplierPlan();

        // 用管理员建一个第二采购员
        Map<String, Object> body = new HashMap<>();
        body.put("username", "buyer02");
        body.put("password", "buyer2026");
        body.put("realName", "李采购");
        body.put("roleCodes", List.of("PURCHASER"));
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body))
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + tokenOf("buyer02", "buyer2026")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @DisplayName("供货商查别人家的单详情返回 403")
    void supplierCannotReadOthersDetail() throws Exception {
        List<Long> orderIds = sendCrossSupplierPlan();

        // 找出绿源那单
        String all = mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + adminToken()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long otherOrderId = 0;
        for (var node : objectMapper.readTree(all).path("data").path("records")) {
            if (!node.path("supplierName").asText().equals("鲜丰食品有限公司")) {
                otherOrderId = node.path("id").asLong();
            }
        }

        mockMvc.perform(get("/api/orders/" + otherOrderId)
                        .header("Authorization", "Bearer " + tokenOf("supplier01", "supplier123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("只能查看自己名下的订单"));
    }

    @Test
    @DisplayName("详情带明细，金额和快照字段对得上")
    void detailCarriesItems() throws Exception {
        List<Long> orderIds = sendCrossSupplierPlan();
        String admin = adminToken();

        // 五花肉那单 325 元
        mockMvc.perform(get("/api/orders/" + orderIds.get(0))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_CONFIRM"))
                .andExpect(jsonPath("$.data.totalAmount").value(325.0))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].productName").value("五花肉"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(32.5))
                .andExpect(jsonPath("$.data.items[0].subtotal").value(325.0));
    }

    @Test
    @DisplayName("按状态筛选")
    void filterByStatus() throws Exception {
        sendCrossSupplierPlan();
        String admin = adminToken();

        mockMvc.perform(get("/api/orders")
                        .param("status", "PENDING_CONFIRM")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/orders")
                        .param("status", "RECEIVED")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @DisplayName("未登录查订单返回 401")
    void anonymousUnauthorized() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());
    }
}
