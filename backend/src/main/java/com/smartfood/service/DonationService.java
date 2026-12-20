package com.smartfood.service;

import com.smartfood.dto.AdminOverviewResponse;
import com.smartfood.dto.BiogasDisposalResponse;
import com.smartfood.dto.ClaimDonationRequest;
import com.smartfood.dto.CollectionRequestResponse;
import com.smartfood.dto.CreateDonationRequest;
import com.smartfood.dto.DonationResponse;
import com.smartfood.dto.DonationStatisticsResponse;
import com.smartfood.dto.UpdateDonationStatusRequest;
import com.smartfood.dto.VerifyPickupRequest;
import com.smartfood.exception.BadRequestException;
import com.smartfood.exception.ResourceNotFoundException;
import com.smartfood.model.BiogasDisposal;
import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.BiogasDisposalRepository;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-way surplus donation lifecycle: DONOR lists food, NGO claims full or partial quantities.
 */
@Service
public class DonationService {

    private static final String CLAIM_CUTOFF_MESSAGE =
            "This food can't be donated as its expiry is near, it will be listed for biogas.";

    private static final Set<DonationStatus> CLAIMABLE_STATUSES =
            Set.of(DonationStatus.AVAILABLE, DonationStatus.PARTIALLY_CLAIMED);

    private static final Set<DonationStatus> BIOGAS_STATUSES =
            Set.of(
                    DonationStatus.EXPIRED_FOR_BIOGAS,
                    DonationStatus.BIOGAS_ASSIGNED,
                    DonationStatus.DISPOSED_TO_BIOGAS
            );

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final DonationRepository donationRepository;
    private final CollectionRequestRepository collectionRequestRepository;
    private final BiogasDisposalRepository biogasDisposalRepository;
    private final UserRepository userRepository;
    private final TrustScoreService trustScoreService;
    private final RealtimeEventService realtimeEventService;

    public DonationService(
            DonationRepository donationRepository,
            CollectionRequestRepository collectionRequestRepository,
            BiogasDisposalRepository biogasDisposalRepository,
            UserRepository userRepository,
            TrustScoreService trustScoreService,
            RealtimeEventService realtimeEventService) {
        this.donationRepository = donationRepository;
        this.collectionRequestRepository = collectionRequestRepository;
        this.biogasDisposalRepository = biogasDisposalRepository;
        this.userRepository = userRepository;
        this.trustScoreService = trustScoreService;
        this.realtimeEventService = realtimeEventService;
    }

    @Transactional
    public DonationResponse createDonation(String donorEmail, CreateDonationRequest request) {
        User donor = findUserByEmail(donorEmail);
        if (donor.getRole() != Role.DONOR) {
            throw new AccessDeniedException("Only DONOR users can list surplus food donations");
        }

        LocalDateTime now = LocalDateTime.now();
        if (!request.expiryTime().isAfter(now)) {
            throw new BadRequestException("Expiry time must be in the future");
        }

        Donation donation = new Donation(
                donor,
                request.foodType().trim(),
                request.totalQuantity(),
                request.unit() != null && !request.unit().isBlank() ? request.unit().trim() : "SERVINGS",
                request.pickupLocation().trim(),
                request.expiryTime()
        );
        donation.setRemainingQuantity(request.totalQuantity());
        donation.setStatus(DonationStatus.AVAILABLE);

        Donation saved = donationRepository.save(donation);
        realtimeEventService.notifyDonationChanged(
                "DONATION_CREATED", saved.getId(), donor.getId(), saved.getStatus().name());
        return DonationResponse.from(saved, now);
    }

    @Transactional(readOnly = true)
    public List<DonationResponse> getAvailableDonations() {
        LocalDateTime now = LocalDateTime.now();
        return donationRepository
                .findByStatusInAndRemainingQuantityGreaterThanAndExpiryTimeAfterOrderByExpiryTimeAsc(
                        CLAIMABLE_STATUSES, 0.0, now)
                .stream()
                .map(donation -> DonationResponse.from(donation, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DonationResponse> getMyDonations(String donorEmail) {
        User donor = findUserByEmail(donorEmail);
        LocalDateTime now = LocalDateTime.now();
        return donationRepository.findByDonorIdOrderByCreatedAtDesc(donor.getId())
                .stream()
                .map(donation -> DonationResponse.from(donation, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CollectionRequestResponse> getDonationRequests(Long donationId, String actorEmail) {
        User actor = findUserByEmail(actorEmail);
        Donation donation = donationRepository.findById(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));

        if (actor.getRole() != Role.ADMIN && !donation.getDonor().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only view requests for your own donations");
        }

        return collectionRequestRepository.findByDonationIdOrderByCreatedAtDesc(donationId)
                .stream()
                .map(CollectionRequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CollectionRequestResponse> getMyNgoRequests(String ngoEmail) {
        User ngo = findUserByEmail(ngoEmail);
        return collectionRequestRepository.findByNgoUserIdOrderByCreatedAtDesc(ngo.getId())
                .stream()
                .map(CollectionRequestResponse::maskedForNgo)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse getAdminOverview() {
        LocalDateTime now = LocalDateTime.now();
        List<DonationResponse> donations = donationRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(d -> DonationResponse.from(d, now))
                .toList();
        List<CollectionRequestResponse> requests = collectionRequestRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(CollectionRequestResponse::from)
                .toList();
        List<BiogasDisposalResponse> disposals = biogasDisposalRepository.findAllByOrderByAssignedAtDesc()
                .stream()
                .map(BiogasDisposalResponse::from)
                .toList();
        return new AdminOverviewResponse(getStatistics(), donations, requests, disposals);
    }

    @Transactional
    public CollectionRequestResponse claimDonation(
            Long donationId,
            String ngoEmail,
            ClaimDonationRequest request) {

        User ngoUser = findUserByEmail(ngoEmail);
        if (ngoUser.getRole() != Role.NGO) {
            throw new AccessDeniedException("Only NGO users can claim donations");
        }

        Donation donation = donationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));

        LocalDateTime now = LocalDateTime.now();
        if (!donation.getExpiryTime().isAfter(now)) {
            throw new BadRequestException("Donation has expired and can no longer be claimed");
        }
        if (!donation.isBeforeClaimCutoff(now)) {
            throw new BadRequestException(CLAIM_CUTOFF_MESSAGE);
        }
        if (!CLAIMABLE_STATUSES.contains(donation.getStatus()) || donation.getRemainingQuantity() <= 0) {
            throw new BadRequestException("Donation is not available for claiming");
        }

        double requestedQuantity = request.requestedQuantity();
        if (requestedQuantity <= 0) {
            throw new BadRequestException("Requested quantity must be greater than 0");
        }
        if (requestedQuantity > donation.getRemainingQuantity()) {
            throw new BadRequestException("Requested quantity exceeds remaining available quantity");
        }

        donation.applyClaim(requestedQuantity, now);
        donationRepository.save(donation);

        String pickupOtp = String.format("%04d", SECURE_RANDOM.nextInt(10000));
        CollectionRequest collectionRequest = new CollectionRequest(donation, ngoUser, requestedQuantity, pickupOtp);
        collectionRequest.setStatus(CollectionRequestStatus.ACCEPTED);
        collectionRequest.setOtpVerified(false);
        collectionRequest.setClaimExpiresAt(now.plusMinutes(10));

        CollectionRequest savedClaim = collectionRequestRepository.save(collectionRequest);
        realtimeEventService.notifyClaimChanged(
                "CLAIM_CREATED",
                donation.getId(),
                savedClaim.getId(),
                donation.getDonor().getId(),
                ngoUser.getId(),
                savedClaim.getStatus().name());

        return CollectionRequestResponse.from(savedClaim);
    }

    @Transactional
    public CollectionRequestResponse verifyPickup(
            Long requestId,
            String actorEmail,
            VerifyPickupRequest request) {

        User actor = findUserByEmail(actorEmail);
        if (actor.getRole() != Role.NGO && actor.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only NGO or ADMIN users can verify pickup OTPs");
        }

        CollectionRequest collectionRequest = collectionRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Collection request not found: " + requestId));

        if (actor.getRole() == Role.NGO && !collectionRequest.getNgoUser().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only verify your own collection requests");
        }
        if (collectionRequest.getStatus() != CollectionRequestStatus.ACCEPTED) {
            throw new BadRequestException("Only ACCEPTED collection requests can be verified for pickup");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(collectionRequest.getDonation().getExpiryTime())) {
            throw new BadRequestException("Donation has expired and pickup can no longer be verified");
        }
        if (collectionRequest.getClaimExpiresAt() != null
                && now.isAfter(collectionRequest.getClaimExpiresAt())) {
            throw new BadRequestException("Pickup claim window (10 minutes) has expired");
        }
        if (collectionRequest.getPickupOtp() == null
                || !collectionRequest.getPickupOtp().equals(request.otp().trim())) {
            throw new BadRequestException("Invalid pickup OTP");
        }

        collectionRequest.setOtpVerified(true);
        collectionRequest.setStatus(CollectionRequestStatus.COLLECTED);
        collectionRequest.setVerifiedAt(LocalDateTime.now());
        CollectionRequest saved = collectionRequestRepository.save(collectionRequest);

        trustScoreService.recordCompletedDonation(saved.getDonation().getDonor());
        realtimeEventService.notifyClaimChanged(
                "PICKUP_VERIFIED",
                saved.getDonation().getId(),
                saved.getId(),
                saved.getDonation().getDonor().getId(),
                saved.getNgoUser().getId(),
                saved.getStatus().name());
        realtimeEventService.notifyTrustChanged(saved.getDonation().getDonor().getId());
        return CollectionRequestResponse.from(saved);
    }

    @Transactional
    public DonationResponse updateDonationStatus(
            Long donationId,
            String actorEmail,
            UpdateDonationStatusRequest request) {

        User actor = findUserByEmail(actorEmail);
        Donation donation = donationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));

        if (actor.getRole() != Role.ADMIN && !donation.getDonor().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only update your own donations");
        }

        if (request.requestId() == null && request.status() == null) {
            throw new BadRequestException("Provide either a donation status or a requestId with requestStatus");
        }

        LocalDateTime now = LocalDateTime.now();

        if (request.requestId() != null) {
            if (request.requestStatus() == null) {
                throw new BadRequestException("requestStatus is required when requestId is provided");
            }
            handleCollectionRequestStatusUpdate(donation, request.requestId(), request.requestStatus(), now);
        }

        if (request.status() != null) {
            applyControlledDonationStatus(donation, actor, request.status(), now);
        }

        Donation saved = donationRepository.save(donation);
        realtimeEventService.notifyDonationChanged(
                "DONATION_STATUS_UPDATED", saved.getId(), saved.getDonor().getId(), saved.getStatus().name());
        return DonationResponse.from(saved, now);
    }

    @Transactional(readOnly = true)
    public List<DonationResponse> getExpiredBiogasDonations() {
        LocalDateTime now = LocalDateTime.now();
        return donationRepository
                .findByStatusInOrderByExpiryTimeAsc(
                        List.of(DonationStatus.EXPIRED_FOR_BIOGAS, DonationStatus.BIOGAS_ASSIGNED))
                .stream()
                .map(donation -> DonationResponse.from(donation, now))
                .toList();
    }

    @Transactional
    public BiogasDisposalResponse claimForBiogas(Long donationId, String partnerEmail) {
        User partner = findUserByEmail(partnerEmail);
        if (partner.getRole() != Role.NGO && partner.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only NGO or ADMIN partners can claim expired food for biogas");
        }

        Donation donation = donationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));

        if (donation.getStatus() != DonationStatus.EXPIRED_FOR_BIOGAS) {
            throw new BadRequestException("Only EXPIRED_FOR_BIOGAS donations can be claimed for biogas diversion");
        }
        if (donation.getRemainingQuantity() == null || donation.getRemainingQuantity() <= 0) {
            throw new BadRequestException("No remaining quantity available for biogas diversion");
        }

        double divertedQuantity = donation.getRemainingQuantity();
        donation.setRemainingQuantity(0.0);
        donation.setStatus(DonationStatus.BIOGAS_ASSIGNED);
        donationRepository.save(donation);

        BiogasDisposal disposal = biogasDisposalRepository.findByDonationId(donationId)
                .orElseGet(() -> new BiogasDisposal(donation, partner, divertedQuantity));
        disposal.setPartnerUser(partner);
        disposal.setDivertedQuantity(divertedQuantity);
        disposal.setDisposed(false);

        BiogasDisposal savedDisposal = biogasDisposalRepository.save(disposal);
        realtimeEventService.notifyBiogasChanged(
                "BIOGAS_CLAIMED", donation.getId(), donation.getDonor().getId());
        return BiogasDisposalResponse.from(savedDisposal);
    }

    @Transactional
    public BiogasDisposalResponse disposeToBiogas(Long donationId, String actorEmail) {
        User actor = findUserByEmail(actorEmail);
        Donation donation = donationRepository.findByIdForUpdate(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Donation not found: " + donationId));

        if (actor.getRole() == Role.DONOR && !donation.getDonor().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You can only dispose your own donations");
        }
        if (donation.getStatus() != DonationStatus.EXPIRED_FOR_BIOGAS
                && donation.getStatus() != DonationStatus.BIOGAS_ASSIGNED) {
            throw new BadRequestException("Only EXPIRED_FOR_BIOGAS or BIOGAS_ASSIGNED donations can be disposed");
        }

        LocalDateTime now = LocalDateTime.now();
        BiogasDisposal disposal = biogasDisposalRepository.findByDonationId(donationId).orElse(null);
        if (disposal == null) {
            if (donation.getRemainingQuantity() == null || donation.getRemainingQuantity() <= 0) {
                throw new BadRequestException("No remaining quantity available for biogas disposal");
            }
            disposal = new BiogasDisposal(donation, actor, donation.getRemainingQuantity());
        }

        disposal.setDisposed(true);
        disposal.setDisposedAt(now);

        donation.setRemainingQuantity(0.0);
        donation.setStatus(DonationStatus.DISPOSED_TO_BIOGAS);
        donationRepository.save(donation);

        BiogasDisposal savedDisposal = biogasDisposalRepository.save(disposal);
        realtimeEventService.notifyBiogasChanged(
                "BIOGAS_DISPOSED", donation.getId(), donation.getDonor().getId());
        return BiogasDisposalResponse.from(savedDisposal);
    }

    @Transactional(readOnly = true)
    public DonationStatisticsResponse getStatistics() {
        long totalDonations = donationRepository.count();
        double totalServingsListed = donationRepository.sumTotalQuantity();
        double totalClaimed = collectionRequestRepository.sumRequestedQuantityByStatuses(
                List.of(CollectionRequestStatus.ACCEPTED, CollectionRequestStatus.COLLECTED));
        double totalCollected = collectionRequestRepository.sumRequestedQuantityByStatuses(
                List.of(CollectionRequestStatus.COLLECTED));
        double totalBiogasDiverted = biogasDisposalRepository
                .sumDivertedQuantityByDonationStatus(DonationStatus.DISPOSED_TO_BIOGAS);

        return new DonationStatisticsResponse(
                totalDonations,
                totalServingsListed,
                totalClaimed,
                totalCollected,
                totalBiogasDiverted
        );
    }

    private void handleCollectionRequestStatusUpdate(
            Donation donation,
            Long requestId,
            CollectionRequestStatus nextStatus,
            LocalDateTime now) {

        CollectionRequest collectionRequest = collectionRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Collection request not found: " + requestId));

        if (!collectionRequest.getDonation().getId().equals(donation.getId())) {
            throw new BadRequestException("Collection request does not belong to donation " + donation.getId());
        }
        if (collectionRequest.getStatus() != CollectionRequestStatus.PENDING
                && collectionRequest.getStatus() != CollectionRequestStatus.ACCEPTED) {
            throw new BadRequestException("Only PENDING or ACCEPTED collection requests can be updated");
        }
        if (nextStatus != CollectionRequestStatus.CANCELLED
                && nextStatus != CollectionRequestStatus.REJECTED
                && nextStatus != CollectionRequestStatus.COLLECTED) {
            throw new BadRequestException("Unsupported target request status: " + nextStatus);
        }

        boolean wasAccepted = collectionRequest.getStatus() == CollectionRequestStatus.ACCEPTED;
        collectionRequest.setStatus(nextStatus);
        collectionRequestRepository.save(collectionRequest);

        boolean restoringQuantity = (nextStatus == CollectionRequestStatus.CANCELLED
                || nextStatus == CollectionRequestStatus.REJECTED)
                && wasAccepted
                && donation.getExpiryTime().isAfter(now)
                && !BIOGAS_STATUSES.contains(donation.getStatus());

        if (restoringQuantity) {
            double restored = Math.min(
                    donation.getTotalQuantity(),
                    donation.getRemainingQuantity() + collectionRequest.getRequestedQuantity());
            donation.setRemainingQuantity(restored);
            if (donation.isBeforeClaimCutoff(now)) {
                donation.setStatus(restored >= donation.getTotalQuantity()
                        ? DonationStatus.AVAILABLE
                        : DonationStatus.PARTIALLY_CLAIMED);
            } else {
                // Inside 1-hour cutoff window: keep remaining quantity locked for biogas
                donation.setStatus(DonationStatus.LOCKED_FOR_BIOGAS);
            }
        }

        if (nextStatus == CollectionRequestStatus.CANCELLED || nextStatus == CollectionRequestStatus.REJECTED) {
            trustScoreService.recordCancelledDonation(donation.getDonor());
            realtimeEventService.notifyTrustChanged(donation.getDonor().getId());
        } else if (nextStatus == CollectionRequestStatus.COLLECTED) {
            trustScoreService.recordCompletedDonation(donation.getDonor());
            realtimeEventService.notifyTrustChanged(donation.getDonor().getId());
        }
        realtimeEventService.notifyClaimChanged(
                "CLAIM_STATUS_UPDATED",
                donation.getId(),
                collectionRequest.getId(),
                donation.getDonor().getId(),
                collectionRequest.getNgoUser().getId(),
                nextStatus.name());
    }

    private void applyControlledDonationStatus(
            Donation donation,
            User actor,
            DonationStatus targetStatus,
            LocalDateTime now) {

        if (donation.getStatus() == DonationStatus.DISPOSED_TO_BIOGAS
                && targetStatus != DonationStatus.DISPOSED_TO_BIOGAS) {
            throw new BadRequestException("Disposed biogas donations cannot change status");
        }
        if (CLAIMABLE_STATUSES.contains(targetStatus)) {
            if (!donation.getExpiryTime().isAfter(now)) {
                throw new BadRequestException("Cannot mark an expired donation as " + targetStatus);
            }
            if (donation.getRemainingQuantity() <= 0) {
                throw new BadRequestException("Cannot mark a fully claimed donation as " + targetStatus);
            }
        }
        if (targetStatus == DonationStatus.FULLY_CLAIMED && donation.getRemainingQuantity() > 0) {
            throw new BadRequestException("Cannot mark donation FULLY_CLAIMED while remaining quantity > 0");
        }

        if (targetStatus == DonationStatus.DISPOSED_TO_BIOGAS) {
            BiogasDisposal disposal = biogasDisposalRepository.findByDonationId(donation.getId())
                    .orElseGet(() -> new BiogasDisposal(donation, actor, donation.getRemainingQuantity()));
            disposal.setDisposed(true);
            disposal.setDisposedAt(now);
            biogasDisposalRepository.save(disposal);
            donation.setRemainingQuantity(0.0);
        }

        donation.setStatus(targetStatus);
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));
    }
}
