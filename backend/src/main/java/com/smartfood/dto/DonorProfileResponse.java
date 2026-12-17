package com.smartfood.dto;

import com.smartfood.model.DonorProfile;

public record DonorProfileResponse(
        Long id,
        Long userId,
        String organizationName,
        String pickupAddress,
        Double trustScore,
        Integer completedDonations,
        Integer cancelledDonations,
        String badge
) {
    public static DonorProfileResponse from(DonorProfile profile) {
        return new DonorProfileResponse(
                profile.getId(),
                profile.getUser().getId(),
                profile.getOrganizationName(),
                profile.getPickupAddress(),
                profile.getTrustScore(),
                profile.getCompletedDonations(),
                profile.getCancelledDonations(),
                profile.getBadge()
        );
    }
}
