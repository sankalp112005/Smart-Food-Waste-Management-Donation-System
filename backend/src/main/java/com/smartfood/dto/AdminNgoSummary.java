package com.smartfood.dto;

public record AdminNgoSummary(
        Long userId,
        String name,
        String email,
        String organizationName,
        String registrationNo,
        String pickupAddress,
        String serviceArea,
        long requestCount
) {
}
