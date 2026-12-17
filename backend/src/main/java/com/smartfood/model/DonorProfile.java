package com.smartfood.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Profile metadata and reputation metrics for a DONOR user.
 */
@Entity
@Table(name = "donor_profiles")
public class DonorProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "organization_name", nullable = false, length = 150)
    private String organizationName;

    @Column(name = "pickup_address", nullable = false, length = 255)
    private String pickupAddress;

    @Column(name = "trust_score", nullable = false)
    private Double trustScore = 5.0;

    @Column(name = "completed_donations", nullable = false)
    private Integer completedDonations = 0;

    @Column(name = "cancelled_donations", nullable = false)
    private Integer cancelledDonations = 0;

    @Column(nullable = false, length = 50)
    private String badge = "NEW_DONOR";

    public DonorProfile() {
    }

    public DonorProfile(User user, String organizationName, String pickupAddress) {
        this.user = user;
        this.organizationName = organizationName;
        this.pickupAddress = pickupAddress;
    }

    @PrePersist
    protected void applyDefaults() {
        if (trustScore == null) {
            trustScore = 5.0;
        }
        if (completedDonations == null) {
            completedDonations = 0;
        }
        if (cancelledDonations == null) {
            cancelledDonations = 0;
        }
        if (badge == null || badge.isBlank()) {
            badge = "NEW_DONOR";
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getOrganizationName() {
        return organizationName;
    }

    public void setOrganizationName(String organizationName) {
        this.organizationName = organizationName;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public void setPickupAddress(String pickupAddress) {
        this.pickupAddress = pickupAddress;
    }

    public Double getTrustScore() {
        return trustScore;
    }

    public void setTrustScore(Double trustScore) {
        this.trustScore = trustScore;
    }

    public Integer getCompletedDonations() {
        return completedDonations;
    }

    public void setCompletedDonations(Integer completedDonations) {
        this.completedDonations = completedDonations;
    }

    public Integer getCancelledDonations() {
        return cancelledDonations;
    }

    public void setCancelledDonations(Integer cancelledDonations) {
        this.cancelledDonations = cancelledDonations;
    }

    public String getBadge() {
        return badge;
    }

    public void setBadge(String badge) {
        this.badge = badge;
    }
}
