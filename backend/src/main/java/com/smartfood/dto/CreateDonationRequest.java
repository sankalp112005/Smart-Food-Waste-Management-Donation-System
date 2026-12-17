package com.smartfood.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public record CreateDonationRequest(
        @NotBlank(message = "Food type is required")
        String foodType,

        @NotNull(message = "Total quantity is required")
        @Positive(message = "Total quantity must be greater than 0")
        Double totalQuantity,

        String unit,

        @NotBlank(message = "Pickup location is required")
        String pickupLocation,

        @NotNull(message = "Expiry time is required")
        @Future(message = "Expiry time must be in the future")
        LocalDateTime expiryTime
) {
}
