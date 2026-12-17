package com.smartfood.repository;

import com.smartfood.model.Donation;
import com.smartfood.model.DonationStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DonationRepository extends JpaRepository<Donation, Long> {
    List<Donation> findByDonorId(Long donorId);

    long countByDonorId(Long donorId);

    List<Donation> findByDonorIdOrderByCreatedAtDesc(Long donorId);

    List<Donation> findAllByOrderByCreatedAtDesc();

    List<Donation> findByStatusInAndRemainingQuantityGreaterThanAndExpiryTimeAfterOrderByExpiryTimeAsc(
            Collection<DonationStatus> statuses,
            Double minRemainingQuantity,
            LocalDateTime now);

    List<Donation> findByStatusInAndRemainingQuantityGreaterThanAndExpiryTimeLessThanEqual(
            Collection<DonationStatus> statuses,
            Double minRemainingQuantity,
            LocalDateTime now);

    List<Donation> findByStatusInOrderByExpiryTimeAsc(Collection<DonationStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Donation d WHERE d.id = :id")
    Optional<Donation> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(SUM(d.totalQuantity), 0.0) FROM Donation d")
    Double sumTotalQuantity();

    @Query("SELECT COALESCE(SUM(d.remainingQuantity), 0.0) FROM Donation d WHERE d.status IN :statuses")
    Double sumRemainingQuantityByStatuses(@Param("statuses") Collection<DonationStatus> statuses);
}
