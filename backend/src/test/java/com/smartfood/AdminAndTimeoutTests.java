package com.smartfood;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.CreateDonationRequest;
import com.smartfood.dto.LoginRequest;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.dto.VerifyPickupRequest;
import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.Role;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.service.SchedulerService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:admintimeout;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AdminAndTimeoutTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CollectionRequestRepository collectionRequestRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private SchedulerService schedulerService;

    @Test
    void expiresUnverifiedClaimsAfterTenMinutesAndEnforcesSingleAdminCrud() throws Exception {
        AuthSession donor = register("Donor Alpha", "donor@alpha.com", Role.DONOR);
        AuthSession ngo = register("NGO Beta", "ngo@beta.com", Role.NGO);
        AuthSession admin = loginAdmin();

        // Donor posts 40 servings
        MvcResult donationRes = mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Pasta", 40.0, "SERVINGS", "5 Elm St", LocalDateTime.now().plusHours(4)))))
                .andExpect(status().isCreated())
                .andReturn();
        long donationId = objectMapper.readTree(donationRes.getResponse().getContentAsString()).get("id").asLong();

        // NGO claims 15 servings -> claimExpiresAt set ~10 minutes ahead
        MvcResult claimRes = mockMvc.perform(post("/api/donations/" + donationId + "/request")
                        .header("Authorization", "Bearer " + ngo.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(15.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.claimExpiresAt").isNotEmpty())
                .andReturn();
        JsonNode claimJson = objectMapper.readTree(claimRes.getResponse().getContentAsString());
        long requestId = claimJson.get("id").asLong();
        String otp = claimJson.get("pickupOtp").asText();

        // Simulate 10-minute window elapsed
        CollectionRequest cr = collectionRequestRepository.findById(requestId).orElseThrow();
        cr.setClaimExpiresAt(LocalDateTime.now().minusSeconds(5));
        collectionRequestRepository.save(cr);

        // OTP verification blocked once expired
        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + ngo.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isBadRequest());

        // Scheduler expires claim and restores 15 servings -> remaining = 40, status = AVAILABLE
        int expiredCount = schedulerService.expireUnverifiedClaims();
        assertThat(expiredCount).isEqualTo(1);
        assertThat(collectionRequestRepository.findById(requestId).orElseThrow().getStatus())
                .isEqualTo(CollectionRequestStatus.EXPIRED);
        Donation restored = donationRepository.findById(donationId).orElseThrow();
        assertThat(restored.getRemainingQuantity()).isEqualTo(40.0);
        assertThat(restored.getStatus()).isEqualTo(DonationStatus.AVAILABLE);

        // Admin management endpoints restricted to ROLE_ADMIN
        mockMvc.perform(get("/api/admin/donors").header("Authorization", "Bearer " + ngo.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/ngos").header("Authorization", "Bearer " + donor.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/donors").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/admin/ngos").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/admin/donations").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Admin deletes donation, NGO, and Donor cleanly
        mockMvc.perform(delete("/api/admin/donations/" + donationId).header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/admin/ngos/" + ngo.userId()).header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/admin/donors/" + donor.userId()).header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/donors").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private AuthSession loginAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin@smartfood.com", "Admin@12345"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new AuthSession(json.get("id").asLong(), json.get("token").asText());
    }

    private AuthSession register(String name, String email, Role role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, "secret123", role))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new AuthSession(json.get("id").asLong(), json.get("token").asText());
    }

    private record AuthSession(Long userId, String token) {
    }
}
