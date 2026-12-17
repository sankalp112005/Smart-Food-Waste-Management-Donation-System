package com.smartfood.controller;

import com.smartfood.dto.BiogasDisposalResponse;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.CollectionRequestResponse;
import com.smartfood.dto.CreateDonationRequest;
import com.smartfood.dto.DonationResponse;
import com.smartfood.dto.UpdateDonationStatusRequest;
import com.smartfood.dto.VerifyPickupRequest;
import com.smartfood.service.DonationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/donations")
public class DonationController {

    private final DonationService donationService;

    public DonationController(DonationService donationService) {
        this.donationService = donationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DonationResponse createDonation(
            Authentication authentication,
            @Valid @RequestBody CreateDonationRequest request) {
        return donationService.createDonation(authentication.getName(), request);
    }

    @GetMapping("/available")
    public List<DonationResponse> getAvailableDonations() {
        return donationService.getAvailableDonations();
    }

    @GetMapping("/my")
    public List<DonationResponse> getMyDonations(Authentication authentication) {
        return donationService.getMyDonations(authentication.getName());
    }

    @GetMapping("/{id}/requests")
    public List<CollectionRequestResponse> getDonationRequests(
            @PathVariable Long id,
            Authentication authentication) {
        return donationService.getDonationRequests(id, authentication.getName());
    }

    @GetMapping("/requests/my")
    public List<CollectionRequestResponse> getMyNgoRequests(Authentication authentication) {
        return donationService.getMyNgoRequests(authentication.getName());
    }

    @GetMapping("/expired-biogas")
    public List<DonationResponse> getExpiredBiogasDonations() {
        return donationService.getExpiredBiogasDonations();
    }

    @PostMapping("/{id}/request")
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionRequestResponse claimDonation(
            @PathVariable Long id,
            Authentication authentication,
            @Valid @RequestBody ClaimDonationRequest request) {
        return donationService.claimDonation(id, authentication.getName(), request);
    }

    @PostMapping("/requests/{requestId}/verify-pickup")
    public CollectionRequestResponse verifyPickup(
            @PathVariable Long requestId,
            Authentication authentication,
            @Valid @RequestBody VerifyPickupRequest request) {
        return donationService.verifyPickup(requestId, authentication.getName(), request);
    }

    @PostMapping("/{id}/biogas-claim")
    @ResponseStatus(HttpStatus.CREATED)
    public BiogasDisposalResponse claimForBiogas(
            @PathVariable Long id,
            Authentication authentication) {
        return donationService.claimForBiogas(id, authentication.getName());
    }

    @PutMapping("/{id}/biogas-dispose")
    public BiogasDisposalResponse disposeToBiogas(
            @PathVariable Long id,
            Authentication authentication) {
        return donationService.disposeToBiogas(id, authentication.getName());
    }

    @PutMapping("/{id}/status")
    public DonationResponse updateDonationStatus(
            @PathVariable Long id,
            Authentication authentication,
            @RequestBody UpdateDonationStatusRequest request) {
        return donationService.updateDonationStatus(id, authentication.getName(), request);
    }
}
