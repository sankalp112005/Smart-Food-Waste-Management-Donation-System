package com.smartfood;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.LoginRequest;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:securityrbac;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SecurityRbacTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void enforcesRoleBasedAccessControlWithJwt() throws Exception {
        String donorToken = registerAndGetToken("Donor User", "donor@test.com", "secret123", Role.DONOR);
        String ngoToken = registerAndGetToken("NGO User", "ngo@test.com", "secret123", Role.NGO);
        String adminToken = loginAndGetToken("admin@smartfood.com", "Admin@12345");

        // Public ADMIN registration is blocked
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Fake Admin", "fake@test.com", "secret123", Role.ADMIN))))
                .andExpect(status().isForbidden());

        // Unauthenticated requests are rejected with 401
        mockMvc.perform(get("/api/donations/statistics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());

        // Login returns valid JWT
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("donor@test.com", "secret123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("DONOR"));

        // /api/donors/** -> ROLE_DONOR or ROLE_ADMIN
        mockMvc.perform(get("/api/donors/dashboard").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/donors/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/donors/dashboard").header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isForbidden());

        // /api/ngos/** -> ROLE_NGO or ROLE_ADMIN
        mockMvc.perform(get("/api/ngos/dashboard").header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/ngos/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/ngos/dashboard").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isForbidden());

        // /api/admin/** -> ROLE_ADMIN only
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isForbidden());

        // /api/donations/statistics -> any authenticated user
        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private String registerAndGetToken(String name, String email, String password, Role role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, password, role))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
