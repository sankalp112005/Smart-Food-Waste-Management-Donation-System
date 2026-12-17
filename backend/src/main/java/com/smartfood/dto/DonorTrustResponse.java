package com.smartfood.dto;

import com.smartfood.model.DonorProfile;

public record DonorTrustResponse(
        Long donorId,
        Double trustScore,
        Integer completedDonations,
        Integer cancelledDonations,
        String badge
) {
    public static DonorTrustResponse from(DonorProfile profile) {
        return new DonorTrustResponse(
                profile.getUser().getId(),
                profile.getTrustScore(),
                profile.getCompletedDonations(),
                profile.getCancelledDonations(),
                profile.getBadge()
        );
    }
}
