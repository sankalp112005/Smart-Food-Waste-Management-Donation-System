package com.smartfood.controller;

import com.smartfood.dto.DonationStatisticsResponse;
import com.smartfood.service.DonationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/donations")
public class DonationStatisticsController {

    private final DonationService donationService;

    public DonationStatisticsController(DonationService donationService) {
        this.donationService = donationService;
    }

    @GetMapping("/statistics")
    public DonationStatisticsResponse statistics() {
        return donationService.getStatistics();
    }
}
