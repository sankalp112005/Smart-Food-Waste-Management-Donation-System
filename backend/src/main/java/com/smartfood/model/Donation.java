package com.smartfood.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Surplus food donation listing supporting partial NGO claims and expiry tracking.
 */
@Entity
@Table(
        name = "donations",
        indexes = {
                @Index(name = "idx_donations_status", columnList = "status"),
                @Index(name = "idx_donations_expiry", columnList = "expiry_time"),
                @Index(name = "idx_donations_donor", columnList = "donor_id")
        }
)
public class Donation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donor_id", nullable = false)
    private User donor;

    @Column(name = "food_type", nullable = false, length = 120)
    private String foodType;

    @Column(name = "total_quantity", nullable = false)
    private Double totalQuantity;

    @Column(name = "remaining_quantity", nullable = false)
    private Double remainingQuantity;

    @Column(nullable = false, length = 30)
    private String unit = "SERVINGS";

    @Column(name = "pickup_location", nullable = false, length = 255)
    private String pickupLocation;

    @Column(name = "expiry_time", nullable = false)
    private LocalDateTime expiryTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DonationStatus status = DonationStatus.AVAILABLE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Donation() {
    }

    public Donation(
            User donor,
            String foodType,
            Double totalQuantity,
            String unit,
            String pickupLocation,
            LocalDateTime expiryTime) {
        this.donor = donor;
        this.foodType = foodType;
        this.totalQuantity = totalQuantity;
        this.remainingQuantity = totalQuantity;
        this.unit = (unit == null || unit.isBlank()) ? "SERVINGS" : unit;
        this.pickupLocation = pickupLocation;
        this.expiryTime = expiryTime;
    }

    @PrePersist
    protected void applyDefaults() {
        if (remainingQuantity == null) {
            remainingQuantity = totalQuantity;
        }
        if (unit == null || unit.isBlank()) {
            unit = "SERVINGS";
        }
        if (status == null) {
            status = DonationStatus.AVAILABLE;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public boolean isBeforeClaimCutoff(LocalDateTime now) {
        return expiryTime != null && now.isBefore(expiryTime.minusHours(1));
    }

    public boolean isClaimable(LocalDateTime now) {
        return remainingQuantity != null
                && remainingQuantity > 0
                && isBeforeClaimCutoff(now)
                && (status == DonationStatus.AVAILABLE || status == DonationStatus.PARTIALLY_CLAIMED);
    }

    /**
     * Deducts claimed servings/quantity and updates status to PARTIALLY_CLAIMED or FULLY_CLAIMED.
     */
    public void applyClaim(double quantity, LocalDateTime now) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Claim quantity must be positive");
        }
        if (!isClaimable(now)) {
            throw new IllegalStateException("Donation is not claimable");
        }
        if (quantity > remainingQuantity) {
            throw new IllegalArgumentException("Claim quantity exceeds remaining quantity");
        }
        remainingQuantity -= quantity;
        status = remainingQuantity == 0.0
                ? DonationStatus.FULLY_CLAIMED
                : DonationStatus.PARTIALLY_CLAIMED;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getDonor() {
        return donor;
    }

    public void setDonor(User donor) {
        this.donor = donor;
    }

    public String getFoodType() {
        return foodType;
    }

    public void setFoodType(String foodType) {
        this.foodType = foodType;
    }

    public Double getTotalQuantity() {
        return totalQuantity;
    }

    public void setTotalQuantity(Double totalQuantity) {
        this.totalQuantity = totalQuantity;
    }

    public Double getRemainingQuantity() {
        return remainingQuantity;
    }

    public void setRemainingQuantity(Double remainingQuantity) {
        this.remainingQuantity = remainingQuantity;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    public void setPickupLocation(String pickupLocation) {
        this.pickupLocation = pickupLocation;
    }

    public LocalDateTime getExpiryTime() {
        return expiryTime;
    }

    public void setExpiryTime(LocalDateTime expiryTime) {
        this.expiryTime = expiryTime;
    }

    public DonationStatus getStatus() {
        return status;
    }

    public void setStatus(DonationStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
