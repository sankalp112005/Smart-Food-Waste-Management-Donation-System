package com.smartfood.repository;

import com.smartfood.model.BiogasDisposal;
import com.smartfood.model.DonationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BiogasDisposalRepository extends JpaRepository<BiogasDisposal, Long> {
    Optional<BiogasDisposal> findByDonationId(Long donationId);

    List<BiogasDisposal> findAllByOrderByAssignedAtDesc();

    void deleteByDonationId(Long donationId);

    void deleteByPartnerUserId(Long partnerUserId);

    @Query("SELECT COALESCE(SUM(bd.divertedQuantity), 0.0) FROM BiogasDisposal bd WHERE bd.donation.status = :status")
    Double sumDivertedQuantityByDonationStatus(@Param("status") DonationStatus status);
}
