package com.smartfood.dto;

import com.smartfood.model.BiogasDisposal;
import com.smartfood.model.DonationStatus;
import java.time.LocalDateTime;

public record BiogasDisposalResponse(
        Long id,
        Long donationId,
        Long partnerUserId,
        String partnerName,
        Double divertedQuantity,
        DonationStatus donationStatus,
        LocalDateTime assignedAt,
        LocalDateTime disposedAt
) {
    public static BiogasDisposalResponse from(BiogasDisposal disposal) {
        return new BiogasDisposalResponse(
                disposal.getId(),
                disposal.getDonation().getId(),
                disposal.getPartnerUser().getId(),
                disposal.getPartnerUser().getName(),
                disposal.getDivertedQuantity(),
                disposal.getDonation().getStatus(),
                disposal.getAssignedAt(),
                disposal.getDisposedAt()
        );
    }
}
