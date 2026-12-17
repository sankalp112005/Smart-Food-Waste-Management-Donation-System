package com.smartfood.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ClaimDonationRequest(
        @NotNull(message = "Requested quantity is required")
        @Positive(message = "Requested quantity must be greater than 0")
        Double requestedQuantity
) {
}
