package com.smartfood;

import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import com.smartfood.model.DonorProfile;
import com.smartfood.model.NgoProfile;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.CollectionRequestRepository;
import com.smartfood.repository.DonationRepository;
import com.smartfood.repository.DonorProfileRepository;
import com.smartfood.repository.NgoProfileRepository;
import com.smartfood.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class JpaSchemaTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DonorProfileRepository donorProfileRepository;

    @Autowired
    private NgoProfileRepository ngoProfileRepository;

    @Autowired
    private DonationRepository donationRepository;

    @Autowired
    private CollectionRequestRepository collectionRequestRepository;

    @Test
    void persistsProfilesDonationsPartialClaimsAndCollectionRequests() {
        User donor = userRepository.save(new User("Kitchen A", "kitchen@test.com", "hashed", Role.DONOR));
        User ngo = userRepository.save(new User("Care NGO", "care@test.com", "hashed", Role.NGO));

        DonorProfile donorProfile = donorProfileRepository.save(
                new DonorProfile(donor, "Kitchen A Org", "12 Market St")
        );
        assertThat(donorProfile.getTrustScore()).isEqualTo(5.0);
        assertThat(donorProfile.getCompletedDonations()).isZero();
        assertThat(donorProfile.getCancelledDonations()).isZero();
        assertThat(donorProfile.getBadge()).isEqualTo("NEW_DONOR");

        NgoProfile ngoProfile = ngoProfileRepository.save(
                new NgoProfile(ngo, "Care NGO", "REG-101", "45 Hope Ave", "Central District")
        );
        assertThat(ngoProfileRepository.findByUserId(ngo.getId())).isPresent();
        assertThat(ngoProfile.getRegistrationNo()).isEqualTo("REG-101");

        LocalDateTime now = LocalDateTime.now();
        Donation donation = donationRepository.save(
                new Donation(donor, "Cooked Rice", 50.0, null, "12 Market St", now.plusHours(4))
        );
        assertThat(donation.getUnit()).isEqualTo("SERVINGS");
        assertThat(donation.getRemainingQuantity()).isEqualTo(50.0);
        assertThat(donation.getStatus()).isEqualTo(DonationStatus.AVAILABLE);

        // Partial claim leaves remaining servings claimable
        donation.applyClaim(20.0, now);
        donationRepository.save(donation);
        assertThat(donation.getRemainingQuantity()).isEqualTo(30.0);
        assertThat(donation.getStatus()).isEqualTo(DonationStatus.PARTIALLY_CLAIMED);
        assertThat(donation.isClaimable(now)).isTrue();

        List<Donation> claimable = donationRepository
                .findByStatusInAndRemainingQuantityGreaterThanAndExpiryTimeAfterOrderByExpiryTimeAsc(
                        List.of(DonationStatus.AVAILABLE, DonationStatus.PARTIALLY_CLAIMED),
                        0.0,
                        now
                );
        assertThat(claimable).hasSize(1);

        // Final claim marks donation FULLY_CLAIMED
        donation.applyClaim(30.0, now);
        donationRepository.save(donation);
        assertThat(donation.getRemainingQuantity()).isEqualTo(0.0);
        assertThat(donation.getStatus()).isEqualTo(DonationStatus.FULLY_CLAIMED);
        assertThat(donation.isClaimable(now)).isFalse();

        CollectionRequest request = collectionRequestRepository.save(
                new CollectionRequest(donation, ngo, 20.0, "4829")
        );
        assertThat(request.getStatus()).isEqualTo(CollectionRequestStatus.PENDING);
        assertThat(request.getOtpVerified()).isFalse();
        assertThat(request.getPickupOtp()).isEqualTo("4829");
        assertThat(request.getCreatedAt()).isNotNull();
    }
}
