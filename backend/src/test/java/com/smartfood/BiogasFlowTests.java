package com.smartfood;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.LoginRequest;
import com.smartfood.dto.RegisterRequest;
import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:biogasflow;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BiogasFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private CollectionRequestRepository collectionRequestRepository;

    @Autowired
    private SchedulerService schedulerService;

    @Test
    void schedulerExpiresStaleDonationsAndTracksBiogasDiversionLifecycle() throws Exception {
        String donorToken = registerAndGetToken("Donor A", "donor@biogas.com", Role.DONOR);
        String otherDonorToken = registerAndGetToken("Donor B", "other@biogas.com", Role.DONOR);
        String ngoToken = registerAndGetToken("Biogas NGO", "ngo@biogas.com", Role.NGO);
        String adminToken = loginAdminToken();

        User donor = userRepository.findByEmail("donor@biogas.com").orElseThrow();
        LocalDateTime now = LocalDateTime.now();

        // Expired partially claimed donation (remaining 25.0) -> should transition to EXPIRED_FOR_BIOGAS
        Donation expiredPartial = new Donation(donor, "Rice & Curry", 40.0, "SERVINGS", "12 Park Rd", now.minusMinutes(5));
        expiredPartial.setRemainingQuantity(25.0);
        expiredPartial.setStatus(DonationStatus.PARTIALLY_CLAIMED);
        expiredPartial = donationRepository.save(expiredPartial);

        // Future available donation -> must remain AVAILABLE
        Donation active = donationRepository.save(
                new Donation(donor, "Fresh Fruit", 20.0, "SERVINGS", "12 Park Rd", now.plusHours(4)));

        // Expired but already zero remaining -> must not transition
        Donation expiredZero = new Donation(donor, "Soup", 10.0, "SERVINGS", "12 Park Rd", now.minusMinutes(5));
        expiredZero.setRemainingQuantity(0.0);
        expiredZero.setStatus(DonationStatus.FULLY_CLAIMED);
        expiredZero = donationRepository.save(expiredZero);

        int transitioned = schedulerService.markExpiredDonationsForBiogas();
        assertThat(transitioned).isEqualTo(1);
        assertThat(donationRepository.findById(expiredPartial.getId()).orElseThrow().getStatus())
                .isEqualTo(DonationStatus.EXPIRED_FOR_BIOGAS);
        assertThat(donationRepository.findById(active.getId()).orElseThrow().getStatus())
                .isEqualTo(DonationStatus.AVAILABLE);
        assertThat(donationRepository.findById(expiredZero.getId()).orElseThrow().getStatus())
                .isEqualTo(DonationStatus.FULLY_CLAIMED);

        // GET /api/donations/expired-biogas accessible to DONOR, NGO, ADMIN
        mockMvc.perform(get("/api/donations/expired-biogas").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(expiredPartial.getId()))
                .andExpect(jsonPath("$[0].status").value("EXPIRED_FOR_BIOGAS"));

        // DONOR cannot biogas-claim (403)
        mockMvc.perform(post("/api/donations/" + expiredPartial.getId() + "/biogas-claim")
                        .header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isForbidden());

        // NGO claims expired food for biogas -> BIOGAS_ASSIGNED, divertedQuantity = 25.0
        mockMvc.perform(post("/api/donations/" + expiredPartial.getId() + "/biogas-claim")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.donationId").value(expiredPartial.getId()))
                .andExpect(jsonPath("$.divertedQuantity").value(25.0))
                .andExpect(jsonPath("$.donationStatus").value("BIOGAS_ASSIGNED"));

        // Double claim rejected (400)
        mockMvc.perform(post("/api/donations/" + expiredPartial.getId() + "/biogas-claim")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Still listed under /expired-biogas while BIOGAS_ASSIGNED, but totalBiogasDiverted is 0 until disposed
        mockMvc.perform(get("/api/donations/expired-biogas").header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("BIOGAS_ASSIGNED"));

        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBiogasDiverted").value(0.0));

        // Non-owner DONOR cannot dispose (403)
        mockMvc.perform(put("/api/donations/" + expiredPartial.getId() + "/biogas-dispose")
                        .header("Authorization", "Bearer " + otherDonorToken))
                .andExpect(status().isForbidden());

        // NGO/ADMIN/owner DONOR marks DISPOSED_TO_BIOGAS -> updates statistics
        mockMvc.perform(put("/api/donations/" + expiredPartial.getId() + "/biogas-dispose")
                        .header("Authorization", "Bearer " + ngoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.donationStatus").value("DISPOSED_TO_BIOGAS"))
                .andExpect(jsonPath("$.divertedQuantity").value(25.0))
                .andExpect(jsonPath("$.disposedAt").isNotEmpty());

        mockMvc.perform(get("/api/donations/expired-biogas").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/donations/statistics").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBiogasDiverted").value(25.0));
    }

    @Test
    void timeoutInsideOneHourCutoffLocksListingAndExpiryMovesToBiogas() throws Exception {
        String donorToken = registerAndGetToken("Donor Timeout", "donor@biogastimeout.com", Role.DONOR);
        String ngoToken = registerAndGetToken("NGO Timeout", "ngo@biogastimeout.com", Role.NGO);
        User donor = userRepository.findByEmail("donor@biogastimeout.com").orElseThrow();

        // Donation with 90m left, NGO claims all 30 servings
        Donation donation = donationRepository.save(
                new Donation(donor, "Pulao", 30.0, "SERVINGS", "8 Lake Rd", LocalDateTime.now().plusMinutes(90)));

        MvcResult claimRes = mockMvc.perform(post("/api/donations/" + donation.getId() + "/request")
                        .header("Authorization", "Bearer " + ngoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(30.0))))
                .andExpect(status().isCreated())
                .andReturn();
        long requestId = objectMapper.readTree(claimRes.getResponse().getContentAsString()).get("id").asLong();

        // Simulate time reaching inside 1-hour cutoff (45m left) AND 10-minute OTP timeout elapsed
        donation.setExpiryTime(LocalDateTime.now().plusMinutes(45));
        donationRepository.save(donation);
        CollectionRequest cr = collectionRequestRepository.findById(requestId).orElseThrow();
        cr.setClaimExpiresAt(LocalDateTime.now().minusSeconds(10));
        collectionRequestRepository.save(cr);

        schedulerService.processExpirations();

        assertThat(collectionRequestRepository.findById(requestId).orElseThrow().getStatus())
                .isEqualTo(CollectionRequestStatus.EXPIRED);
        Donation locked = donationRepository.findById(donation.getId()).orElseThrow();
        assertThat(locked.getRemainingQuantity()).isEqualTo(30.0);
        assertThat(locked.getStatus()).isEqualTo(DonationStatus.LOCKED_FOR_BIOGAS);

        // Cannot re-claim locked donation
        mockMvc.perform(post("/api/donations/" + donation.getId() + "/request")
                        .header("Authorization", "Bearer " + ngoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ClaimDonationRequest(10.0))))
                .andExpect(status().isBadRequest());

        // Once expiryTime passes, scheduler transitions LOCKED_FOR_BIOGAS -> EXPIRED_FOR_BIOGAS
        locked.setExpiryTime(LocalDateTime.now().minusMinutes(1));
        donationRepository.save(locked);

        schedulerService.processExpirations();

        assertThat(donationRepository.findById(donation.getId()).orElseThrow().getStatus())
                .isEqualTo(DonationStatus.EXPIRED_FOR_BIOGAS);
        mockMvc.perform(get("/api/donations/expired-biogas").header("Authorization", "Bearer " + donorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(donation.getId()))
                .andExpect(jsonPath("$[0].status").value("EXPIRED_FOR_BIOGAS"));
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
