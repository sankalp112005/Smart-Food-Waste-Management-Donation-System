package com.smartfood.dto;

import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import java.time.LocalDateTime;

public record DonationResponse(
        Long id,
        Long donorId,
        String donorName,
        String foodType,
        Double totalQuantity,
        Double remainingQuantity,
        String unit,
        String pickupLocation,
        LocalDateTime expiryTime,
        DonationStatus status,
        String urgencyLevel,
        boolean claimLocked,
        LocalDateTime createdAt
) {
    public static DonationResponse from(Donation donation, LocalDateTime now) {
        String urgency = donation.getExpiryTime().isBefore(now.plusHours(3)) ? "URGENT" : "NORMAL";
        boolean claimLocked = donation.getStatus() == DonationStatus.LOCKED_FOR_BIOGAS
                || (!now.isBefore(donation.getExpiryTime().minusHours(1)) && now.isBefore(donation.getExpiryTime()));
        return new DonationResponse(
                donation.getId(),
                donation.getDonor().getId(),
                donation.getDonor().getName(),
                donation.getFoodType(),
                donation.getTotalQuantity(),
                donation.getRemainingQuantity(),
                donation.getUnit(),
                donation.getPickupLocation(),
                donation.getExpiryTime(),
                donation.getStatus(),
                urgency,
                claimLocked,
                donation.getCreatedAt()
        );
    }
}
