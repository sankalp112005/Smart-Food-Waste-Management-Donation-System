package com.smartfood.config;

import java.sql.Connection;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures PostgreSQL check constraints created by earlier ddl-auto=update runs stay synced with enum values.
 */
@Component
@Order(0)
public class PostgresConstraintSyncConfig implements ApplicationRunner {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    public PostgresConstraintSyncConfig(DataSource dataSource, JdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String dbProduct;
        try (Connection connection = dataSource.getConnection()) {
            dbProduct = connection.getMetaData().getDatabaseProductName();
        }
        if (!"PostgreSQL".equalsIgnoreCase(dbProduct)) {
            return;
        }

        jdbcTemplate.execute(
                "ALTER TABLE collection_requests DROP CONSTRAINT IF EXISTS collection_requests_status_check");
        jdbcTemplate.execute(
                "ALTER TABLE collection_requests ADD CONSTRAINT collection_requests_status_check "
                        + "CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'COLLECTED', 'CANCELLED', 'EXPIRED'))");

        jdbcTemplate.execute(
                "ALTER TABLE donations DROP CONSTRAINT IF EXISTS donations_status_check");
        jdbcTemplate.execute(
                "ALTER TABLE donations ADD CONSTRAINT donations_status_check "
                        + "CHECK (status IN ('AVAILABLE', 'PARTIALLY_CLAIMED', 'FULLY_CLAIMED', "
                        + "'LOCKED_FOR_BIOGAS', 'EXPIRED_FOR_BIOGAS', 'BIOGAS_ASSIGNED', 'DISPOSED_TO_BIOGAS'))");
    }
}
