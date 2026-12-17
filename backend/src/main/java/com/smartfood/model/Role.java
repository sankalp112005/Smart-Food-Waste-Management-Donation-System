package com.smartfood.model;

/**
 * Application roles mapped to Spring Security authorities (ROLE_ADMIN, ROLE_DONOR, ROLE_NGO).
 */
public enum Role {
    ADMIN,
    DONOR,
    NGO;

    public String authority() {
        return "ROLE_" + name();
    }
}
