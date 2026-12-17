-- Reference SQL DDL (MySQL 8+) matching Phase 2 JPA entities

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL
);

CREATE TABLE IF NOT EXISTS donor_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    organization_name VARCHAR(150) NOT NULL,
    pickup_address VARCHAR(255) NOT NULL,
    trust_score DOUBLE NOT NULL DEFAULT 5.0,
    completed_donations INT NOT NULL DEFAULT 0,
    cancelled_donations INT NOT NULL DEFAULT 0,
    badge VARCHAR(50) NOT NULL DEFAULT 'NEW_DONOR',
    CONSTRAINT fk_donor_profile_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ngo_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    organization_name VARCHAR(150) NOT NULL,
    registration_no VARCHAR(80) NOT NULL UNIQUE,
    pickup_address VARCHAR(255) NOT NULL,
    service_area VARCHAR(150) NOT NULL,
    CONSTRAINT fk_ngo_profile_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS donations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    donor_id BIGINT NOT NULL,
    food_type VARCHAR(120) NOT NULL,
    total_quantity DOUBLE NOT NULL,
    remaining_quantity DOUBLE NOT NULL,
    unit VARCHAR(30) NOT NULL DEFAULT 'SERVINGS',
    pickup_location VARCHAR(255) NOT NULL,
    expiry_time DATETIME(6) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    created_at DATETIME(6) NOT NULL,
    INDEX idx_donations_status (status),
    INDEX idx_donations_expiry (expiry_time),
    INDEX idx_donations_donor (donor_id),
    CONSTRAINT fk_donations_donor FOREIGN KEY (donor_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS collection_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    donation_id BIGINT NOT NULL,
    ngo_user_id BIGINT NOT NULL,
    requested_quantity DOUBLE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    pickup_otp VARCHAR(4),
    otp_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    claim_expires_at DATETIME(6),
    verified_at DATETIME(6),
    INDEX idx_requests_donation (donation_id),
    INDEX idx_requests_ngo_user (ngo_user_id),
    INDEX idx_requests_status (status),
    INDEX idx_requests_claim_expires (claim_expires_at),
    CONSTRAINT fk_requests_donation FOREIGN KEY (donation_id) REFERENCES donations (id) ON DELETE CASCADE,
    CONSTRAINT fk_requests_ngo_user FOREIGN KEY (ngo_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS biogas_disposals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    donation_id BIGINT NOT NULL UNIQUE,
    partner_user_id BIGINT NOT NULL,
    diverted_quantity DOUBLE NOT NULL,
    disposed BOOLEAN NOT NULL DEFAULT FALSE,
    assigned_at DATETIME(6) NOT NULL,
    disposed_at DATETIME(6),
    CONSTRAINT fk_biogas_donation FOREIGN KEY (donation_id) REFERENCES donations (id) ON DELETE CASCADE,
    CONSTRAINT fk_biogas_partner_user FOREIGN KEY (partner_user_id) REFERENCES users (id)
);
