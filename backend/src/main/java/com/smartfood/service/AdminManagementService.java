package com.smartfood.service;

import com.smartfood.dto.AdminDonorSummary;
import com.smartfood.dto.AdminNgoSummary;
import com.smartfood.dto.DonationResponse;
import com.smartfood.exception.BadRequestException;
import com.smartfood.exception.ResourceNotFoundException;
import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.DonorProfile;
import com.smartfood.model.NgoProfile;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.BiogasDisposalRepository;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.DonorProfileRepository;
import com.smartfood.repository.NgoProfileRepository;
import com.smartfood.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin-only listing and FK-safe removal operations for donors, NGOs, and donations.
 */
@Service
public class AdminManagementService {

    private static final Set<DonationStatus> BIOGAS_TERMINAL =
            Set.of(DonationStatus.BIOGAS_ASSIGNED, DonationStatus.DISPOSED_TO_BIOGAS);

    private final UserRepository userRepository;
    private final DonorProfileRepository donorProfileRepository;
    private final NgoProfileRepository ngoProfileRepository;
    private final DonationRepository donationRepository;
    private final CollectionRequestRepository collectionRequestRepository;
    private final BiogasDisposalRepository biogasDisposalRepository;
    private final RealtimeEventService realtimeEventService;

    public AdminManagementService(
            UserRepository userRepository,
            DonorProfileRepository donorProfileRepository,
            NgoProfileRepository ngoProfileRepository,
            DonationRepository donationRepository,
            CollectionRequestRepository collectionRequestRepository,
            BiogasDisposalRepository biogasDisposalRepository,
            RealtimeEventService realtimeEventService) {
        this.userRepository = userRepository;
        this.donorProfileRepository = donorProfileRepository;
        this.ngoProfileRepository = ngoProfileRepository;
        this.donationRepository = donationRepository;
        this.collectionRequestRepository = collectionRequestRepository;
        this.biogasDisposalRepository = biogasDisposalRepository;
        this.realtimeEventService = realtimeEventService;
    }

    @Transactional(readOnly = true)
    public List<AdminDonorSummary> listDonors() {
        return userRepository.findByRoleOrderByIdDesc(Role.DONOR).stream()
                .map(user -> {
                    DonorProfile profile = donorProfileRepository.findByUserId(user.getId()).orElse(null);
                    long count = donationRepository.countByDonorId(user.getId());
                    return new AdminDonorSummary(
                            user.getId(),
                            user.getName(),
                            user.getEmail(),
                            profile != null ? profile.getOrganizationName() : user.getName(),
                            profile != null ? profile.getPickupAddress() : "-",
                            profile != null ? profile.getTrustScore() : 5.0,
                            profile != null ? profile.getCompletedDonations() : 0,
                            profile != null ? profile.getCancelledDonations() : 0,
                            profile != null ? profile.getBadge() : "NEW_DONOR",
                            count
                    );
                })
                .toList();
    }

    @Transactional
    public void deleteDonor(Long donorUserId) {
        User donor = userRepository.findById(donorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Donor not found: " + donorUserId));
        if (donor.getRole() != Role.DONOR) {
            throw new BadRequestException("User " + donorUserId + " is not a DONOR");
        }

        List<Donation> donations = donationRepository.findByDonorId(donorUserId);
        for (Donation donation : donations) {
            deleteDonationDependents(donation.getId());
        }
        donationRepository.deleteAll(donations);
        donorProfileRepository.deleteByUserId(donorUserId);
        userRepository.delete(donor);
        realtimeEventService.notifyAdminChanged("DONOR_DELETED", donorUserId);
    }

    @Transactional(readOnly = true)
    public List<AdminNgoSummary> listNgos() {
        return userRepository.findByRoleOrderByIdDesc(Role.NGO).stream()
                .map(user -> {
                    NgoProfile profile = ngoProfileRepository.findByUserId(user.getId()).orElse(null);
                    long count = collectionRequestRepository.countByNgoUserId(user.getId());
                    return new AdminNgoSummary(
                            user.getId(),
                            user.getName(),
                            user.getEmail(),
                            profile != null ? profile.getOrganizationName() : user.getName(),
                            profile != null ? profile.getRegistrationNo() : "-",
                            profile != null ? profile.getPickupAddress() : "-",
                            profile != null ? profile.getServiceArea() : "-",
                            count
                    );
                })
                .toList();
    }

    @Transactional
    public void deleteNgo(Long ngoUserId) {
        User ngo = userRepository.findById(ngoUserId)
                .orElseThrow(() -> new ResourceNotFoundException("NGO not found: " + ngoUserId));
        if (ngo.getRole() != Role.NGO) {
            throw new BadRequestException("User " + ngoUserId + " is not an NGO");
        }

        LocalDateTime now = LocalDateTime.now();
        List<CollectionRequest> requests = collectionRequestRepository.findByNgoUserId(ngoUserId);
        for (CollectionRequest req : requests) {
            if (req.getStatus() == CollectionRequestStatus.ACCEPTED) {
                Donation donation = req.getDonation();
                if (!BIOGAS_TERMINAL.contains(donation.getStatus()) && donation.getExpiryTime().isAfter(now)) {
                    double restored = Math.min(
                            donation.getTotalQuantity(),
                            donation.getRemainingQuantity() + req.getRequestedQuantity());
                    donation.setRemainingQuantity(restored);
                    if (donation.isBeforeClaimCutoff(now)) {
                        donation.setStatus(restored >= donation.getTotalQuantity()
                                ? DonationStatus.AVAILABLE
                                : DonationStatus.PARTIALLY_CLAIMED);
                    } else {
                        donation.setStatus(DonationStatus.LOCKED_FOR_BIOGAS);
                    }
                    donationRepository.save(donation);
                }
            }
        }

        collectionRequestRepository.deleteByNgoUserId(ngoUserId);
        biogasDisposalRepository.deleteByPartnerUserId(ngoUserId);
        ngoProfileRepository.deleteByUserId(ngoUserId);
        userRepository.delete(ngo);
        realtimeEventService.notifyAdminChanged("NGO_DELETED", ngoUserId);
    }

    @Transactional(readOnly = true)
    public List<DonationResponse> listDonations() {
        LocalDateTime now = LocalDateTime.now();
        return donationRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(d -> DonationResponse.from(d, now))
                .toList();
    }

    @Transactional
    public void deleteDonation(Long donationId) {
        Donation donation = donationRepository.findById(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));
        deleteDonationDependents(donationId);
        donationRepository.delete(donation);
        realtimeEventService.notifyAdminChanged("DONATION_DELETED", donationId);
    }

    private void deleteDonationDependents(Long donationId) {
        biogasDisposalRepository.deleteByDonationId(donationId);
        collectionRequestRepository.deleteByDonationId(donationId);
    }
}
