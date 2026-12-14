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

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 送达 / 收货 / 未送达。重点是收货那一步：状态推进 + 库存累加，
 * 两件事必须一起成，而且只能成一次。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderDeliveryTest {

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

    /** 建一张只有五花肉的简单计划并发送，返回子单 id */
    private long sendPorkOrder() throws Exception {
        String planBody = objectMapper.writeValueAsString(Map.of(
                "items", List.of(Map.of("productId", productId("五花肉"), "quantity", 10))));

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

    private double stockOf(long productId) throws Exception {
        String response = mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("stockQuantity").asDouble();
    }

    /** 接单再送达，两个动作连着做，省得每个用例都写一遍 */
    private void deliver(long orderId) throws Exception {
        String token = supplierToken();
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("接单后可以标记送达，写入送达时间")
    void supplierDelivers() throws Exception {
        long orderId = sendPorkOrder();
        String token = supplierToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.deliveredAt").isNotEmpty());
    }

    @Test
    @DisplayName("没接单就送达，被状态机挡住")
    void cannotDeliverBeforeConfirm() throws Exception {
        long orderId = sendPorkOrder();

        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("收货后状态变已收货，并累加商品库存")
    void receiveIncreasesStock() throws Exception {
        long orderId = sendPorkOrder();
        long porkId = productId("五花肉");
        double before = stockOf(porkId);

        deliver(orderId);
        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.receivedAt").isNotEmpty());

        assertEquals(before + 10, stockOf(porkId), 0.001);
    }

    @Test
    @DisplayName("重复收货被拒，库存不会加第二次")
    void cannotReceiveTwice() throws Exception {
        long orderId = sendPorkOrder();
        long porkId = productId("五花肉");
        double before = stockOf(porkId);

        deliver(orderId);
        String token = buyerToken();
        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        assertEquals(before + 10, stockOf(porkId), 0.001);
    }

    @Test
    @DisplayName("没送达就收货，被状态机挡住")
    void cannotReceiveBeforeDeliver() throws Exception {
        long orderId = sendPorkOrder();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("未送达必须填原因")
    void notDeliveredNeedsReason() throws Exception {
        long orderId = sendPorkOrder();
        deliver(orderId);

        mockMvc.perform(post("/api/orders/" + orderId + "/not-delivered")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("标记未送达后状态和原因都落库")
    void notDeliveredRecordsReason() throws Exception {
        long orderId = sendPorkOrder();
        deliver(orderId);

        mockMvc.perform(post("/api/orders/" + orderId + "/not-delivered")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "司机路上抛锚，改明天")))
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(jsonPath("$.data.status").value("NOT_DELIVERED"))
                .andExpect(jsonPath("$.data.notDeliveredReason").value("司机路上抛锚，改明天"));
    }

    @Test
    @DisplayName("拒收后供货商补交，状态回到已送达，采购员能再次收货")
    void supplierRedeliversThenBuyerReceives() throws Exception {
        long orderId = sendPorkOrder();
        deliver(orderId);
        String buyer = buyerToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/not-delivered")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "缺两箱，明天补")))
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk());

        // 补交
        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + supplierToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.notDeliveredReason").value(nullValue()));

        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("采购员没有 order:deliver，不能替供货商确认送达")
    void purchaserCannotDeliver() throws Exception {
        long orderId = sendPorkOrder();
        deliver(orderId);

        mockMvc.perform(post("/api/orders/" + orderId + "/not-delivered")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "车辆故障")))
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + buyerToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("收货后再标记未送达被状态机挡住")
    void cannotMarkNotDeliveredAfterReceive() throws Exception {
        long orderId = sendPorkOrder();
        deliver(orderId);
        String token = buyerToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/not-delivered")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "晚了")))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("供货商送达不了别人家的单")
    void cannotDeliverOthers() throws Exception {
        long orderId = sendPorkOrder();
        String token = supplierToken();

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + tokenOf("supplier02", "supplier123")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("一张单走完整链路：待确认 → 已接单 → 已送达 → 已收货")
    void fullFlow() throws Exception {
        long orderId = sendPorkOrder();
        String supplier = supplierToken();
        String buyer = buyerToken();

        assertEquals("PENDING_CONFIRM", statusOf(orderId, buyer));

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        assertEquals("CONFIRMED", statusOf(orderId, buyer));

        mockMvc.perform(post("/api/orders/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + supplier))
                .andExpect(status().isOk());
        assertEquals("DELIVERED", statusOf(orderId, buyer));

        mockMvc.perform(post("/api/orders/" + orderId + "/receive")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk());
        assertEquals("RECEIVED", statusOf(orderId, buyer));
    }

    private String statusOf(long orderId, String token) throws Exception {
        String response = mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").path("status").asText();
    }
}
