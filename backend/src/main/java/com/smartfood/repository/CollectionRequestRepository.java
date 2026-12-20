package com.smartfood.repository;

import com.smartfood.model.CollectionRequest;
import com.smartfood.model.CollectionRequestStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CollectionRequestRepository extends JpaRepository<CollectionRequest, Long> {
    List<CollectionRequest> findByDonationId(Long donationId);

    List<CollectionRequest> findByDonationIdOrderByCreatedAtDesc(Long donationId);

    List<CollectionRequest> findByNgoUserId(Long ngoUserId);

    List<CollectionRequest> findByNgoUserIdOrderByCreatedAtDesc(Long ngoUserId);

    List<CollectionRequest> findAllByOrderByCreatedAtDesc();

    List<CollectionRequest> findByDonationIdAndStatus(Long donationId, CollectionRequestStatus status);

    List<CollectionRequest> findByStatusAndOtpVerifiedFalseAndClaimExpiresAtLessThanEqual(
            CollectionRequestStatus status,
            LocalDateTime now);

    @Query("SELECT cr FROM CollectionRequest cr "
            + "WHERE cr.status IN :statuses AND cr.otpVerified = false "
            + "AND (cr.claimExpiresAt <= :now OR cr.donation.expiryTime <= :now)")
    List<CollectionRequest> findExpiredUnverifiedRequests(
            @Param("statuses") Collection<CollectionRequestStatus> statuses,
            @Param("now") LocalDateTime now);

    long countByNgoUserId(Long ngoUserId);

    void deleteByDonationId(Long donationId);

    void deleteByNgoUserId(Long ngoUserId);

    @Query("SELECT COALESCE(SUM(cr.requestedQuantity), 0.0) FROM CollectionRequest cr WHERE cr.status IN :statuses")
    Double sumRequestedQuantityByStatuses(@Param("statuses") Collection<CollectionRequestStatus> statuses);
}
