package com.smartfood.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyPickupRequest(
        @NotBlank(message = "OTP is required")
        @Pattern(regexp = "\\d{4}", message = "OTP must be a 4-digit numeric code")
        String otp
) {
}
