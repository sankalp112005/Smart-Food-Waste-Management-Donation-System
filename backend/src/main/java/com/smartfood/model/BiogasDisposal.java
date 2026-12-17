package com.smartfood.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Tracks leftover expired food diverted to a biogas/waste partner.
 */
@Entity
@Table(name = "biogas_disposals")
public class BiogasDisposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donation_id", nullable = false, unique = true)
    private Donation donation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partner_user_id", nullable = false)
    private User partnerUser;

    @Column(name = "diverted_quantity", nullable = false)
    private Double divertedQuantity;

    @Column(nullable = false)
    private Boolean disposed = false;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private LocalDateTime assignedAt;

    @Column(name = "disposed_at")
    private LocalDateTime disposedAt;

    public BiogasDisposal() {
    }

    public BiogasDisposal(Donation donation, User partnerUser, Double divertedQuantity) {
        this.donation = donation;
        this.partnerUser = partnerUser;
        this.divertedQuantity = divertedQuantity;
    }

    @PrePersist
    protected void applyDefaults() {
        if (disposed == null) {
            disposed = false;
        }
        if (assignedAt == null) {
            assignedAt = LocalDateTime.now();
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

    public User getPartnerUser() {
        return partnerUser;
    }

    public void setPartnerUser(User partnerUser) {
        this.partnerUser = partnerUser;
    }

    public Double getDivertedQuantity() {
        return divertedQuantity;
    }

    public void setDivertedQuantity(Double divertedQuantity) {
        this.divertedQuantity = divertedQuantity;
    }

    public Boolean getDisposed() {
        return disposed;
    }

    public void setDisposed(Boolean disposed) {
        this.disposed = disposed;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public void setAssignedAt(LocalDateTime assignedAt) {
        this.assignedAt = assignedAt;
    }

    public LocalDateTime getDisposedAt() {
        return disposedAt;
    }

    public void setDisposedAt(LocalDateTime disposedAt) {
        this.disposedAt = disposedAt;
    }
}
