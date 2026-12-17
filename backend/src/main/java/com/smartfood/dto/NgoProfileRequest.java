package com.smartfood.dto;

import jakarta.validation.constraints.NotBlank;

public record NgoProfileRequest(
        @NotBlank(message = "Organization name is required")
        String organizationName,

        @NotBlank(message = "Registration number is required")
        String registrationNo,

        @NotBlank(message = "Pickup address is required")
        String pickupAddress,

        @NotBlank(message = "Service area is required")
        String serviceArea,

        Long userId
) {
}
