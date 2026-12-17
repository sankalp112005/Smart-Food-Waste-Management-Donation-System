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
 * NGO claim request for a specific quantity of a food donation with 4-digit pickup OTP verification.
 */
@Entity
@Table(
        name = "collection_requests",
        indexes = {
                @Index(name = "idx_requests_donation", columnList = "donation_id"),
                @Index(name = "idx_requests_ngo_user", columnList = "ngo_user_id"),
                @Index(name = "idx_requests_status", columnList = "status"),
                @Index(name = "idx_requests_claim_expires", columnList = "claim_expires_at")
        }
)
public class CollectionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donation_id", nullable = false)
    private Donation donation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ngo_user_id", nullable = false)
    private User ngoUser;

    @Column(name = "requested_quantity", nullable = false)
    private Double requestedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CollectionRequestStatus status = CollectionRequestStatus.PENDING;

    @Column(name = "pickup_otp", length = 4)
    private String pickupOtp;

    @Column(name = "otp_verified", nullable = false)
    private Boolean otpVerified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "claim_expires_at")
    private LocalDateTime claimExpiresAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    public CollectionRequest() {
    }

    public CollectionRequest(Donation donation, User ngoUser, Double requestedQuantity, String pickupOtp) {
        this.donation = donation;
        this.ngoUser = ngoUser;
        this.requestedQuantity = requestedQuantity;
        this.pickupOtp = pickupOtp;
    }

    @PrePersist
    protected void applyDefaults() {
        if (status == null) {
            status = CollectionRequestStatus.PENDING;
        }
        if (otpVerified == null) {
            otpVerified = false;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Donation getDonation() {
        return donation;
    }

    public void setDonation(Donation donation) {
        this.donation = donation;
    }

    public User getNgoUser() {
        return ngoUser;
    }

    public void setNgoUser(User ngoUser) {
        this.ngoUser = ngoUser;
    }

    public Double getRequestedQuantity() {
        return requestedQuantity;
    }

    public void setRequestedQuantity(Double requestedQuantity) {
        this.requestedQuantity = requestedQuantity;
    }

    public CollectionRequestStatus getStatus() {
        return status;
    }

    public void setStatus(CollectionRequestStatus status) {
        this.status = status;
    }

    public String getPickupOtp() {
        return pickupOtp;
    }

    public void setPickupOtp(String pickupOtp) {
        this.pickupOtp = pickupOtp;
    }

    public Boolean getOtpVerified() {
        return otpVerified;
    }

    public void setOtpVerified(Boolean otpVerified) {
        this.otpVerified = otpVerified;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getClaimExpiresAt() {
        return claimExpiresAt;
    }

    public void setClaimExpiresAt(LocalDateTime claimExpiresAt) {
        this.claimExpiresAt = claimExpiresAt;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }
}
