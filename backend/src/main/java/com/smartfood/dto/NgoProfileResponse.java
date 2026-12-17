package com.smartfood.dto;

import com.smartfood.model.NgoProfile;

public record NgoProfileResponse(
        Long id,
        Long userId,
        String organizationName,
        String registrationNo,
        String pickupAddress,
        String serviceArea
) {
    public static NgoProfileResponse from(NgoProfile profile) {
        return new NgoProfileResponse(
                profile.getId(),
                profile.getUser().getId(),
                profile.getOrganizationName(),
                profile.getRegistrationNo(),
                profile.getPickupAddress(),
                profile.getServiceArea()
        );
    }
}
