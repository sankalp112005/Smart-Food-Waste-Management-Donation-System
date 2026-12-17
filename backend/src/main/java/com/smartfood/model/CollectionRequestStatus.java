package com.smartfood.model;

/**
 * Fulfillment states for an NGO's collection request against a donation.
 */
public enum CollectionRequestStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    COLLECTED,
    CANCELLED,
    EXPIRED
}
