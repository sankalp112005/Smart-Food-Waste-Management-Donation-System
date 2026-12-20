package com.smartfood.service;

import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically expires timed-out 10-minute pickup claims, unverified claims past expiry,
 * and expired surplus donations into the biogas diversion workflow.
 */
@Service
public class SchedulerService {

    private static final List<DonationStatus> EXPIRABLE_STATUSES =
            List.of(
                    DonationStatus.AVAILABLE,
                    DonationStatus.PARTIALLY_CLAIMED,
                    DonationStatus.LOCKED_FOR_BIOGAS
            );

    private static final List<CollectionRequestStatus> OPEN_REQUEST_STATUSES =
            List.of(CollectionRequestStatus.PENDING, CollectionRequestStatus.ACCEPTED);

    private static final Set<DonationStatus> TERMINAL_BIOGAS_STATUSES =
            Set.of(DonationStatus.BIOGAS_ASSIGNED, DonationStatus.DISPOSED_TO_BIOGAS);

    private final DonationRepository donationRepository;
    private final CollectionRequestRepository collectionRequestRepository;
    private final RealtimeEventService realtimeEventService;

    public SchedulerService(
            DonationRepository donationRepository,
            CollectionRequestRepository collectionRequestRepository,
            RealtimeEventService realtimeEventService) {
        this.donationRepository = donationRepository;
        this.collectionRequestRepository = collectionRequestRepository;
        this.realtimeEventService = realtimeEventService;
    }

    @Scheduled(fixedRateString = "${app.scheduler.expiry-rate-ms:30000}")
    @Transactional
    public void processExpirations() {
        expireUnverifiedClaims();
        markExpiredDonationsForBiogas();
    }

    @Transactional
    public int expireUnverifiedClaims() {
        LocalDateTime now = LocalDateTime.now();
        List<CollectionRequest> timedOut = collectionRequestRepository
                .findExpiredUnverifiedRequests(OPEN_REQUEST_STATUSES, now);

        if (timedOut.isEmpty()) {
            return 0;
        }

        for (CollectionRequest request : timedOut) {
            boolean wasAccepted = request.getStatus() == CollectionRequestStatus.ACCEPTED;
            request.setStatus(CollectionRequestStatus.EXPIRED);
            collectionRequestRepository.save(request);

            Donation donation = donationRepository.findByIdForUpdate(request.getDonation().getId())
                    .orElse(request.getDonation());

            double restored = donation.getRemainingQuantity();
            if (wasAccepted) {
                restored = Math.min(
                        donation.getTotalQuantity(),
                        donation.getRemainingQuantity() + request.getRequestedQuantity());
                donation.setRemainingQuantity(restored);
            }

            if (!TERMINAL_BIOGAS_STATUSES.contains(donation.getStatus())) {
                if (donation.isBeforeClaimCutoff(now)) {
                    donation.setStatus(restored >= donation.getTotalQuantity()
                            ? DonationStatus.AVAILABLE
                            : DonationStatus.PARTIALLY_CLAIMED);
                } else if (donation.getExpiryTime().isAfter(now)) {
                    // Inside 1-hour cutoff window: lock remaining quantity for biogas instead of re-opening claims
                    donation.setStatus(DonationStatus.LOCKED_FOR_BIOGAS);
                } else {
                    donation.setStatus(DonationStatus.EXPIRED_FOR_BIOGAS);
                }
            }
            donationRepository.save(donation);
            realtimeEventService.notifyClaimChanged(
                    "CLAIM_EXPIRED",
                    donation.getId(),
                    request.getId(),
                    donation.getDonor().getId(),
                    request.getNgoUser().getId(),
                    CollectionRequestStatus.EXPIRED.name());
            if (donation.getStatus() == DonationStatus.EXPIRED_FOR_BIOGAS) {
                realtimeEventService.notifyBiogasChanged(
                        "DONATION_EXPIRED_FOR_BIOGAS",
                        donation.getId(),
                        donation.getDonor().getId());
            }
        }

        return timedOut.size();
    }

    @Transactional
    public int markExpiredDonationsForBiogas() {
        LocalDateTime now = LocalDateTime.now();
        List<Donation> expired = donationRepository
                .findByStatusInAndRemainingQuantityGreaterThanAndExpiryTimeLessThanEqual(
                        EXPIRABLE_STATUSES, 0.0, now);

        if (expired.isEmpty()) {
            return 0;
        }

        expired.forEach(donation -> donation.setStatus(DonationStatus.EXPIRED_FOR_BIOGAS));
        donationRepository.saveAll(expired);
        expired.forEach(donation -> realtimeEventService.notifyBiogasChanged(
                "DONATION_EXPIRED_FOR_BIOGAS",
                donation.getId(),
                donation.getDonor().getId()));
        return expired.size();
    }
}
