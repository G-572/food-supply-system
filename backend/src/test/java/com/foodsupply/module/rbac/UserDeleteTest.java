package com.foodsupply.module.rbac;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 删账号。重点不在"能删"，而在"什么情况下不许删"。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserDeleteTest {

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

    /** 建一个干净的采购员，返回 id */
    private long createCleanUser(String username) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        body.put("password", "clean123");
        body.put("realName", "临时工");
        body.put("roleCodes", List.of("PURCHASER"));

        String response = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body))
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(response).path("data").asLong();
    }

    @Test
    @DisplayName("删掉没有业务数据的账号")
    void deleteCleanUser() throws Exception {
        long id = createCleanUser("tempworker");

        mockMvc.perform(delete("/api/users/" + id)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/" + id)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("不能删自己的账号")
    void cannotDeleteSelf() throws Exception {
        mockMvc.perform(delete("/api/users/1")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能删除自己的账号"));
    }

    @Test
    @DisplayName("删不存在的账号返回 404")
    void deleteMissing() throws Exception {
        mockMvc.perform(delete("/api/users/99999")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("名下有采购计划的账号不能删，提示改用停用")
    void cannotDeleteUserWithPlans() throws Exception {
        // buyer01 先建一张计划
        String products = mockMvc.perform(get("/api/products")
                        .param("pageSize", "1")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long productId = objectMapper.readTree(products).path("data").path("records").get(0).path("id").asLong();

        String planBody = objectMapper.writeValueAsString(Map.of(
                "items", List.of(Map.of("productId", productId, "quantity", 1))));
        mockMvc.perform(post("/api/plans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planBody)
                        .header("Authorization", "Bearer " + tokenOf("buyer01", "buyer123")))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/2")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("停用")));
    }

    @Test
    @DisplayName("采购员没有 user:delete，删除被拒")
    void purchaserCannotDelete() throws Exception {
        long id = createCleanUser("anotherone");

        mockMvc.perform(delete("/api/users/" + id)
                        .header("Authorization", "Bearer " + tokenOf("buyer01", "buyer123")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("删供货商账号后，它绑定的供货商本身还在")
    void deleteSupplierAccountKeepsSupplier() throws Exception {
        // supplier01 是 id=3，没有采购计划，可以删
        mockMvc.perform(delete("/api/users/3")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/suppliers?keyword=鲜丰")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }
}
