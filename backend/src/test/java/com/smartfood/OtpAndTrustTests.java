package com.smartfood;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.CreateDonationRequest;
import com.smartfood.dto.DonorProfileRequest;
import com.smartfood.dto.LoginRequest;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.dto.UpdateDonationStatusRequest;
import com.smartfood.dto.VerifyPickupRequest;
import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonorProfile;
import com.smartfood.model.Role;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.DonorProfileRepository;
import com.smartfood.service.TrustScoreService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:otptrust;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class OtpAndTrustTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DonorProfileRepository donorProfileRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private CollectionRequestRepository collectionRequestRepository;

    @Autowired
    private TrustScoreService trustScoreService;

    @Test
    void generatesOtpAndQrPayloadVerifiesPickupAndUpdatesTrustScoreAndBadges() throws Exception {
        AuthSession donor = register("Kitchen One", "donor@otp.com", Role.DONOR);
        AuthSession ngo1 = register("NGO One", "ngo1@otp.com", Role.NGO);
        AuthSession ngo2 = register("NGO Two", "ngo2@otp.com", Role.NGO);
        AuthSession admin = loginAdmin();

        mockMvc.perform(post("/api/donors")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DonorProfileRequest("Kitchen One", "10 Main St", null))))
                .andExpect(status().isOk());

        // Default trust profile before any donations
        mockMvc.perform(get("/api/donors/" + donor.userId() + "/trust")
                        .header("Authorization", "Bearer " + ngo1.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustScore").value(5.0))
                .andExpect(jsonPath("$.completedDonations").value(0))
                .andExpect(jsonPath("$.cancelledDonations").value(0))
                .andExpect(jsonPath("$.badge").value("NEW_DONOR"));

        // Donor creates a 60-serving donation
        MvcResult donationRes = mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Meals", 60.0, "SERVINGS", "10 Main St", LocalDateTime.now().plusHours(5)))))
                .andExpect(status().isCreated())
                .andReturn();
        long donationId = objectMapper.readTree(donationRes.getResponse().getContentAsString()).get("id").asLong();

        // NGO 1 claims 25 servings -> receives 4-digit OTP and FOODSHARE QR payload
        MvcResult claimRes = mockMvc.perform(post("/api/donations/" + donationId + "/request")
                        .header("Authorization", "Bearer " + ngo1.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(25.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.otpVerified").value(false))
                .andReturn();

        JsonNode claimJson = objectMapper.readTree(claimRes.getResponse().getContentAsString());
        long requestId = claimJson.get("id").asLong();
        String otp = claimJson.get("pickupOtp").asText();
        assertThat(otp).matches("\\d{4}");
        assertThat(claimJson.get("qrPayload").asText())
                .isEqualTo("FOODSHARE:" + donationId + ":" + requestId + ":" + otp);

        // Verify Donor, NGO, and Admin read endpoints used by Phase 6 UI
        mockMvc.perform(get("/api/donations/my").header("Authorization", "Bearer " + donor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/donations/" + donationId + "/requests").header("Authorization", "Bearer " + donor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pickupOtp").value(otp));

        mockMvc.perform(get("/api/donations/requests/my").header("Authorization", "Bearer " + ngo1.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pickupOtp").isEmpty());

        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statistics.totalDonations").value(1));

        // RBAC: DONOR and non-owning NGO cannot verify pickup (403)
        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + ngo2.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isForbidden());

        // Wrong OTP fails with 400
        String wrongOtp = otp.equals("0000") ? "9999" : "0000";
        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + ngo1.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(wrongOtp))))
                .andExpect(status().isBadRequest());

        // Correct OTP marks COLLECTED, sets verifiedAt, increments completedDonations, updates totalCollected
        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + ngo1.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COLLECTED"))
                .andExpect(jsonPath("$.otpVerified").value(true))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        // Re-verifying already collected request fails with 400
        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + donor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCollected").value(25.0));

        // NGO 2 claims 15 servings and donor cancels -> cancelledDonations += 1, trustScore drops to 2.5
        MvcResult claim2Res = mockMvc.perform(post("/api/donations/" + donationId + "/request")
                        .header("Authorization", "Bearer " + ngo2.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(15.0))))
                .andExpect(status().isCreated())
                .andReturn();
        long request2Id = objectMapper.readTree(claim2Res.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/donations/" + donationId + "/status")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateDonationStatusRequest(null, request2Id, CollectionRequestStatus.CANCELLED))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/donors/" + donor.userId() + "/trust")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedDonations").value(1))
                .andExpect(jsonPath("$.cancelledDonations").value(1))
                .andExpect(jsonPath("$.trustScore").value(2.5))
                .andExpect(jsonPath("$.badge").value("NEW_DONOR"));

        // Verify badge thresholds: >=3 -> VERIFIED_KITCHEN, >=10 -> TOP_CONTRIBUTOR
        DonorProfile profile = donorProfileRepository.findByUserId(donor.userId()).orElseThrow();
        profile.setCompletedDonations(3);
        trustScoreService.recalculate(profile);
        assertThat(profile.getBadge()).isEqualTo("VERIFIED_KITCHEN");
        assertThat(profile.getTrustScore()).isEqualTo(3.75);

        profile.setCompletedDonations(10);
        trustScoreService.recalculate(profile);
        assertThat(profile.getBadge()).isEqualTo("TOP_CONTRIBUTOR");
    }

    @Test
    void preservesTenMinuteOtpWindowAcrossOneHourCutoffUnlessDonationExpires() throws Exception {
        AuthSession donor = register("Kitchen Window", "donor@window.com", Role.DONOR);
        AuthSession ngo = register("NGO Window", "ngo@window.com", Role.NGO);

        // Claim created at expiryTime - 62m (allowed before 1h cutoff)
        MvcResult donationRes = mockMvc.perform(post("/api/donations")
                        .header("Authorization", "Bearer " + donor.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateDonationRequest("Biryani", 20.0, "SERVINGS", "9 River Rd", LocalDateTime.now().plusMinutes(62)))))
                .andExpect(status().isCreated())
                .andReturn();
        long donationId = objectMapper.readTree(donationRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult claimRes = mockMvc.perform(post("/api/donations/" + donationId + "/request")
                        .header("Authorization", "Bearer " + ngo.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(10.0))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode claimJson = objectMapper.readTree(claimRes.getResponse().getContentAsString());
        long requestId = claimJson.get("id").asLong();
        String otp = claimJson.get("pickupOtp").asText();

        // Simulate 4 minutes passing: now is at expiryTime - 58m (inside 1h cutoff), OTP window still has 6m left
        Donation donation = donationRepository.findById(donationId).orElseThrow();
        donation.setExpiryTime(LocalDateTime.now().plusMinutes(58));
        donationRepository.save(donation);
        CollectionRequest cr = collectionRequestRepository.findById(requestId).orElseThrow();
        cr.setClaimExpiresAt(LocalDateTime.now().plusMinutes(6));
        collectionRequestRepository.save(cr);

        mockMvc.perform(post("/api/donations/requests/" + requestId + "/verify-pickup")
                        .header("Authorization", "Bearer " + ngo.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyPickupRequest(otp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COLLECTED"))
                .andExpect(jsonPath("$.otpVerified").value(true));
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
