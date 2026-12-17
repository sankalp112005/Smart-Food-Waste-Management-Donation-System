package com.smartfood.service;

import com.smartfood.dto.DonorTrustResponse;
import com.smartfood.exception.ResourceNotFoundException;
import com.smartfood.model.DonorProfile;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.DonorProfileRepository;
import com.smartfood.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes donor trust score (0.0-5.0) and achievement badges from completed vs cancelled outcomes.
 */
@Service
public class TrustScoreService {

    private final DonorProfileRepository donorProfileRepository;
    private final UserRepository userRepository;

    public TrustScoreService(
            DonorProfileRepository donorProfileRepository,
            UserRepository userRepository) {
        this.donorProfileRepository = donorProfileRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public DonorProfile recordCompletedDonation(User donor) {
        DonorProfile profile = getOrCreateProfile(donor);
        profile.setCompletedDonations(profile.getCompletedDonations() + 1);
        recalculate(profile);
        return donorProfileRepository.save(profile);
    }

    @Transactional
    public DonorProfile recordCancelledDonation(User donor) {
        DonorProfile profile = getOrCreateProfile(donor);
        profile.setCancelledDonations(profile.getCancelledDonations() + 1);
        recalculate(profile);
        return donorProfileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public DonorTrustResponse getDonorTrust(Long donorId) {
        DonorProfile profile = donorProfileRepository.findByUserId(donorId).orElse(null);
        if (profile != null) {
            return DonorTrustResponse.from(profile);
        }

        User user = userRepository.findById(donorId).orElse(null);
        if (user != null && user.getRole() == Role.DONOR) {
            return new DonorTrustResponse(user.getId(), 5.0, 0, 0, "NEW_DONOR");
        }

        DonorProfile byProfileId = donorProfileRepository.findById(donorId)
                .orElseThrow(() -> new ResourceNotFoundException("Donor not found: " + donorId));
        return DonorTrustResponse.from(byProfileId);
    }

    public void recalculate(DonorProfile profile) {
        int completed = profile.getCompletedDonations() != null ? profile.getCompletedDonations() : 0;
        int cancelled = profile.getCancelledDonations() != null ? profile.getCancelledDonations() : 0;
        int total = completed + cancelled;

        double score = total == 0
                ? 5.0
                : Math.round((5.0 * completed / total) * 100.0) / 100.0;
        profile.setTrustScore(score);

        if (completed >= 10) {
            profile.setBadge("TOP_CONTRIBUTOR");
        } else if (completed >= 3) {
            profile.setBadge("VERIFIED_KITCHEN");
        } else {
            profile.setBadge("NEW_DONOR");
        }
    }

    private DonorProfile getOrCreateProfile(User donor) {
        return donorProfileRepository.findByUserId(donor.getId())
                .orElseGet(() -> donorProfileRepository.save(
                        new DonorProfile(donor, donor.getName(), "Pending address update")));
    }
}
