package com.smartfood.dto;

public record DonationStatisticsResponse(
        long totalDonations,
        double totalServingsListed,
        double totalClaimed,
        double totalCollected,
        double totalBiogasDiverted
) {
}
