package com.smartfood.controller;

import com.smartfood.dto.NgoProfileRequest;
import com.smartfood.dto.NgoProfileResponse;
import com.smartfood.service.ProfileService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ngos")
public class NgoController {

    private final ProfileService profileService;

    public NgoController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @PostMapping
    public NgoProfileResponse upsertProfile(
            Authentication authentication,
            @Valid @RequestBody NgoProfileRequest request) {
        return profileService.upsertNgoProfile(authentication.getName(), request);
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(Authentication authentication) {
        return Map.of(
                "module", "ngo",
                "message", "NGO RBAC endpoint active",
                "principal", authentication.getName(),
                "authorities", authentication.getAuthorities().stream().map(Object::toString).toList()
        );
    }
}
