package com.smartfood.dto;

import java.util.List;

public record AdminOverviewResponse(
        DonationStatisticsResponse statistics,
        List<DonationResponse> donations,
        List<CollectionRequestResponse> requests,
        List<BiogasDisposalResponse> biogasDisposals
) {
}
