package com.smartfood.dto;

import jakarta.validation.constraints.NotBlank;

public record DonorProfileRequest(
        @NotBlank(message = "Organization name is required")
        String organizationName,

        @NotBlank(message = "Pickup address is required")
        String pickupAddress,

        Long userId
) {
}
