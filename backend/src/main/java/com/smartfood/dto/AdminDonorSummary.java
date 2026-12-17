package com.smartfood.dto;

public record AdminDonorSummary(
        Long userId,
        String name,
        String email,
        String organizationName,
        String pickupAddress,
        Double trustScore,
        Integer completedDonations,
        Integer cancelledDonations,
        String badge,
        long donationCount
) {
}
