package com.foodsupply.module.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接单 / 驳回 / 取消。测两件事：状态白名单挡住了非法跳转，
 * 以及越权操作被拒。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderActionTest {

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

    private long productId(String keyword) throws Exception {
        String response = mockMvc.perform(get("/api/products")
                        .param("keyword", keyword)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("records").get(0).path("id").asLong();
    }

    /** 建一张跨两家供货商的计划并发出去，返回 供货商名 -> 子单 id */
    private Map<String, Long> sendPlan() throws Exception {
        String planBody = objectMapper.writeValueAsString(Map.of(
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

        Map<String, Long> result = new HashMap<>();
        objectMapper.readTree(sent).path("data").path("orders").forEach(o ->
                result.put(o.path("supplierName").asText(), o.path("id").asLong()));
        return result;
    }

    /** 按计划 id 找它拆出来的单，合并草稿的用例要用 */
    private long findOrderIdOfPlan(long planId, String token) throws Exception {
        String response = mockMvc.perform(get("/api/orders")
                        .param("pageSize", "50")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        for (com.fasterxml.jackson.databind.JsonNode node
                : objectMapper.readTree(response).path("data").path("records")) {
            if (node.path("planId").asLong() == planId) {
                return node.path("id").asLong();
            }
        }
        throw new IllegalStateException("计划 " + planId + " 没有拆出订单");
    }

    private String statusOf(long orderId, String token) throws Exception {
        String response = mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("status").asText();
    }

    @Test
    @DisplayName("供货商接单，状态变已接单并写入接单时间")
    void supplierConfirms() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmedAt").isNotEmpty());
    }

    @Test
    @DisplayName("同一张单不能接两次")
    void cannotConfirmTwice() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");
        String token = supplierToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("已接单")));
    }

    @Test
    @DisplayName("待确认的单可以驳回")
    void supplierRejects() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/reject")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    @Test
    @DisplayName("接了单之后不能再驳回")
    void cannotRejectAfterConfirm() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");
        String token = supplierToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/reject")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("采购员能取消自己计划下的单")
    void purchaserCancelsOwn() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("驳回单重新编辑：明细回到草稿，原单作废")
    void purchaserReeditsRejected() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/reject")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        String response = mockMvc.perform(post("/api/orders/" + orderId + "/reedit")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long planId = objectMapper.readTree(response).path("data").asLong();
        org.junit.jupiter.api.Assertions.assertTrue(planId > 0, "应该返回草稿计划 id");

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(get("/api/plans/" + planId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.items.length()", org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    @DisplayName("管理员也能把别人的驳回单放回草稿")
    void adminReeditsRejected() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/reject")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/reedit")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("另二张单被驳回后重新编辑，明细累加进同一张草稿")
    void reeditMergesIntoDraft() throws Exception {
        long firstOrder = sendPlan().get("鲜丰食品有限公司");
        long secondOrder = sendPlan().get("鲜丰食品有限公司");
        String buyer = buyerToken();
        String supplier = supplierToken();

        mockMvc.perform(post("/api/orders/" + firstOrder + "/reject")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        String first = mockMvc.perform(post("/api/orders/" + firstOrder + "/reedit")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long planId = objectMapper.readTree(first).path("data").asLong();

        mockMvc.perform(post("/api/orders/" + secondOrder + "/reject")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        String second = mockMvc.perform(post("/api/orders/" + secondOrder + "/reedit")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        org.junit.jupiter.api.Assertions.assertEquals(planId,
                objectMapper.readTree(second).path("data").asLong(),
                "同一天的第二张驳回单应合并进同一张草稿");
    }

    @Test
    @DisplayName("供货商不能重新编辑，权限码都没有")
    void supplierCannotReedit() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/reject")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/reedit")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("已收货的单不能重新编辑")
    void cannotReeditReceived() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");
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

        mockMvc.perform(post("/api/orders/" + orderId + "/reedit")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("供货商没有 order:cancel，取消被拒")
    void supplierCannotCancel() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("接别人家的单返回 403")
    void cannotConfirmOthers() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + tokenOf("supplier02", "supplier123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("只能操作自己名下的订单"));
    }

    @Test
    @DisplayName("采购员没有 order:confirm，接单被拒")
    void purchaserCannotConfirm() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("接单后仍可取消，取消是供货商之外的合法出口")
    void cancelAfterConfirm() throws Exception {
        long orderId = sendPlan().get("鲜丰食品有限公司");

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
}
