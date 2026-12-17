package com.smartfood.dto;

import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.DonationStatus;

public record UpdateDonationStatusRequest(
        DonationStatus status,
        Long requestId,
        CollectionRequestStatus requestStatus
) {
}
