package com.foodsupply.module.dashboard;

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
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardControllerTest {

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

    @Test
    @DisplayName("管理员首页：用户、供货商、商品、本月采购四张卡")
    void adminSummary() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenOf("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.stats.length()").value(4))
                .andExpect(jsonPath("$.data.stats[0].key").value("users"))
                .andExpect(jsonPath("$.data.todoTotal").isNumber());
    }

    @Test
    @DisplayName("采购员首页：草稿计划、待收货、未送达、本月采购")
    void purchaserSummary() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenOf("buyer01", "buyer123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("PURCHASER"))
                .andExpect(jsonPath("$.data.stats[0].key").value("draft"))
                .andExpect(jsonPath("$.data.todoTitle").value("已送达待收货"));
    }

    @Test
    @DisplayName("供货商首页只算自家的单")
    void supplierSummary() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenOf("supplier02", "supplier123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPPLIER"))
                .andExpect(jsonPath("$.data.stats[0].key").value("pending"))
                .andExpect(jsonPath("$.data.todoTitle").value("待接单的订单"));
    }
}
