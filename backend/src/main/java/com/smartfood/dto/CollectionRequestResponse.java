package com.smartfood.dto;

import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.DonationStatus;
import java.time.LocalDateTime;

public record CollectionRequestResponse(
        Long id,
        Long donationId,
        String foodType,
        String unit,
        String pickupLocation,
        Long ngoUserId,
        String ngoName,
        Double requestedQuantity,
        Double donationRemainingQuantity,
        DonationStatus donationStatus,
        CollectionRequestStatus status,
        String pickupOtp,
        Boolean otpVerified,
        String qrPayload,
        LocalDateTime createdAt,
        LocalDateTime claimExpiresAt,
        LocalDateTime donationExpiryTime,
        LocalDateTime verifiedAt
) {
    public static CollectionRequestResponse from(CollectionRequest request) {
        return build(request, true);
    }

    public static CollectionRequestResponse maskedForNgo(CollectionRequest request) {
        return build(request, false);
    }

    private static CollectionRequestResponse build(CollectionRequest request, boolean includeSecretOtp) {
        String otp = includeSecretOtp ? request.getPickupOtp() : null;
        String qrPayload = otp != null
                ? "FOODSHARE:" + request.getDonation().getId() + ":" + request.getId() + ":" + otp
                : null;
        return new CollectionRequestResponse(
                request.getId(),
                request.getDonation().getId(),
                request.getDonation().getFoodType(),
                request.getDonation().getUnit(),
                request.getDonation().getPickupLocation(),
                request.getNgoUser().getId(),
                request.getNgoUser().getName(),
                request.getRequestedQuantity(),
                request.getDonation().getRemainingQuantity(),
                request.getDonation().getStatus(),
                request.getStatus(),
                otp,
                request.getOtpVerified(),
                qrPayload,
                request.getCreatedAt(),
                request.getClaimExpiresAt(),
                request.getDonation().getExpiryTime(),
                request.getVerifiedAt()
        );
    }
}
