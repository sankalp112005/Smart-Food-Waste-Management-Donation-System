package com.smartfood.controller;

import com.smartfood.dto.AdminDonorSummary;
import com.smartfood.dto.AdminNgoSummary;
import com.smartfood.dto.AdminOverviewResponse;
import com.smartfood.dto.DonationResponse;
import com.smartfood.service.AdminManagementService;
import com.smartfood.service.DonationService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final DonationService donationService;
    private final AdminManagementService adminManagementService;

    public AdminController(
            DonationService donationService,
            AdminManagementService adminManagementService) {
        this.donationService = donationService;
        this.adminManagementService = adminManagementService;
    }

    @GetMapping("/overview")
    public AdminOverviewResponse overview() {
        return donationService.getAdminOverview();
    }

    @GetMapping("/donors")
    public List<AdminDonorSummary> listDonors() {
        return adminManagementService.listDonors();
    }

    @DeleteMapping("/donors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDonor(@PathVariable Long id) {
        adminManagementService.deleteDonor(id);
    }

    @GetMapping("/ngos")
    public List<AdminNgoSummary> listNgos() {
        return adminManagementService.listNgos();
    }

    @DeleteMapping("/ngos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNgo(@PathVariable Long id) {
        adminManagementService.deleteNgo(id);
    }

    @GetMapping("/donations")
    public List<DonationResponse> listDonations() {
        return adminManagementService.listDonations();
    }

    @DeleteMapping("/donations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDonation(@PathVariable Long id) {
        adminManagementService.deleteDonation(id);
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(Authentication authentication) {
        return Map.of(
                "module", "admin",
                "message", "Admin RBAC endpoint active",
                "principal", authentication.getName(),
                "authorities", authentication.getAuthorities().stream().map(Object::toString).toList()
        );
    }
}
