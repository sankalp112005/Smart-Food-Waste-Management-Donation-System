package com.smartfood;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.CreateDonationRequest;
import com.smartfood.dto.DonorProfileRequest;
import com.smartfood.dto.LoginRequest;
import com.smartfood.dto.NgoProfileRequest;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.dto.UpdateDonationStatusRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.UserRepository;
import java.time.LocalDateTime;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:donationflow;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class DonationFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void enforcesOneWayPartialQuantityFlowUrgencyCancellationAndStatistics() throws Exception {
        String donorToken = registerAndGetToken("Donor One", "donor1@flow.com", Role.DONOR);
        String otherDonorToken = registerAndGetToken("Donor Two", "donor2@flow.com", Role.DONOR);
        String ngo1Token = registerAndGetToken("NGO One", "ngo1@flow.com", Role.NGO);
        String ngo2Token = registerAndGetToken("NGO Two", "ngo2@flow.com", Role.NGO);
        String adminToken = loginAdminToken();

        // 1 & 2: Profiles + RBAC
        mockMvc.perform(post("/api/donors")
                        .header("Authorization", "Bearer " + donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DonorProfileRequest("Bistro A", "10 Main St", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.badge").value("NEW_DONOR"));

        mockMvc.perform(post("/api/donors")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DonorProfileRequest("Blocked", "Addr", null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/ngos")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new NgoProfileRequest("Care NGO", "NGO-2026-1", "22 Oak St", "Downtown", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationNo").value("NGO-2026-1"));

        // 3: Only DONOR can list donations
        LocalDateTime now = LocalDateTime.now();
        MvcResult normalRes = mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Pasta", 40.0, "SERVINGS", "10 Main St", now.plusHours(6)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingQuantity").value(40.0))
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andReturn();
        long normalId = objectMapper.readTree(normalRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult urgentRes = mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Sandwiches", 50.0, null, "10 Main St", now.plusHours(2)))))
                .andExpect(status().isCreated())
                .andReturn();
        long urgentId = objectMapper.readTree(urgentRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Blocked", 10.0, null, "Loc", now.plusHours(2)))))
                .andExpect(status().isForbidden());

        // 4: GET /api/donations/available sorted by expiryTime ASC with urgencyLevel
        mockMvc.perform(get("/api/donations/available").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/donations/available").header("Authorization", "Bearer " + ngo1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(urgentId))
                .andExpect(jsonPath("$[0].urgencyLevel").value("URGENT"))
                .andExpect(jsonPath("$[1].id").value(normalId))
                .andExpect(jsonPath("$[1].urgencyLevel").value("NORMAL"));

        // 5: Partial claim by NGO 1 (30 of 50) -> PARTIALLY_CLAIMED
        MvcResult claim1Res = mockMvc.perform(post("/api/donations/" + urgentId + "/request")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(30.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.donationRemainingQuantity").value(20.0))
                .andExpect(jsonPath("$.donationStatus").value("PARTIALLY_CLAIMED"))
                .andReturn();
        long claim1Id = objectMapper.readTree(claim1Res.getResponse().getContentAsString()).get("id").asLong();

        // Exceeding remaining quantity fails with 400
        mockMvc.perform(post("/api/donations/" + urgentId + "/request")
                        .header("Authorization", "Bearer " + ngo2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(25.0))))
                .andExpect(status().isBadRequest());

        // Second NGO claims remaining 20 -> FULLY_CLAIMED
        mockMvc.perform(post("/api/donations/" + urgentId + "/request")
                        .header("Authorization", "Bearer " + ngo2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(20.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.donationRemainingQuantity").value(0.0))
                .andExpect(jsonPath("$.donationStatus").value("FULLY_CLAIMED"));

        // 6: Other donor cannot update someone else's donation -> 403
        mockMvc.perform(put("/api/donations/" + urgentId + "/status")
                        .header("Authorization", "Bearer " + otherDonorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateDonationStatusRequest(null, claim1Id, CollectionRequestStatus.CANCELLED))))
                .andExpect(status().isForbidden());

        // Owner cancels NGO 1's request before expiry -> restores 30 servings and status PARTIALLY_CLAIMED
        mockMvc.perform(put("/api/donations/" + urgentId + "/status")
                        .header("Authorization", "Bearer " + donorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateDonationStatusRequest(null, claim1Id, CollectionRequestStatus.CANCELLED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingQuantity").value(30.0))
                .andExpect(jsonPath("$.status").value("PARTIALLY_CLAIMED"));

        // Expired donation cannot be claimed -> 400; missing donation -> 404
        User donor = userRepository.findByEmail("donor1@flow.com").orElseThrow();
        Donation expired = donationRepository.save(
                new Donation(donor, "Old Bread", 15.0, "SERVINGS", "10 Main St", now.minusMinutes(10)));
        mockMvc.perform(post("/api/donations/" + expired.getId() + "/request")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(5.0))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/donations/99999/request")
                        .header("Authorization", "Bearer " + ngo1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(5.0))))
                .andExpect(status().isNotFound());

        // Admin marks expired donation as EXPIRED_FOR_BIOGAS
        mockMvc.perform(put("/api/donations/" + expired.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateDonationStatusRequest(DonationStatus.EXPIRED_FOR_BIOGAS, null, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED_FOR_BIOGAS"));

        // 7: Statistics endpoint (EXPIRED_FOR_BIOGAS not disposed yet => totalBiogasDiverted = 0)
        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDonations").value(3))
                .andExpect(jsonPath("$.totalServingsListed").value(105.0))
                .andExpect(jsonPath("$.totalClaimed").value(20.0))
                .andExpect(jsonPath("$.totalCollected").value(0.0))
                .andExpect(jsonPath("$.totalBiogasDiverted").value(0.0));
    }

    private String loginAdminToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin@smartfood.com", "Admin@12345"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String registerAndGetToken(String name, String email, Role role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(name, email, "secret123", role))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
