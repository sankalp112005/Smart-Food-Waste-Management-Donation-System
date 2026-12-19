package com.smartfood.model;

/**
 * Lifecycle states of a food donation from listing through NGO claim or biogas diversion.
 */
public enum DonationStatus {
    AVAILABLE,
    PARTIALLY_CLAIMED,
    FULLY_CLAIMED,
    LOCKED_FOR_BIOGAS,
    EXPIRED_FOR_BIOGAS,
    BIOGAS_ASSIGNED,
    DISPOSED_TO_BIOGAS
}
