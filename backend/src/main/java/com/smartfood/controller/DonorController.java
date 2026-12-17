package com.smartfood.controller;

import com.smartfood.dto.DonorProfileRequest;
import com.smartfood.dto.DonorProfileResponse;
import com.smartfood.dto.DonorTrustResponse;
import com.smartfood.service.ProfileService;
import com.smartfood.service.TrustScoreService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/donors")
public class DonorController {

    private final ProfileService profileService;
    private final TrustScoreService trustScoreService;

    public DonorController(ProfileService profileService, TrustScoreService trustScoreService) {
        this.profileService = profileService;
        this.trustScoreService = trustScoreService;
    }

    @PostMapping
    public DonorProfileResponse upsertProfile(
            Authentication authentication,
            @Valid @RequestBody DonorProfileRequest request) {
        return profileService.upsertDonorProfile(authentication.getName(), request);
    }

    @GetMapping("/{donorId}/trust")
    public DonorTrustResponse getTrust(@PathVariable Long donorId) {
        return trustScoreService.getDonorTrust(donorId);
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(Authentication authentication) {
        return Map.of(
                "module", "donor",
                "message", "Donor RBAC endpoint active",
                "principal", authentication.getName(),
                "authorities", authentication.getAuthorities().stream().map(Object::toString).toList()
        );
    }
}
