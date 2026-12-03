package com.matthung.ecospeak;

import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit fixture for existing service regressions; API identity tests use AccountService. */
public final class TestUsers {
    public static final String OWNER = "00000000-0000-0000-0000-000000000001";

    private TestUsers() {
    }

    public static void ensure(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO app_user (id, google_subject, email, display_name, created_at,"
                + " last_login_at) VALUES (?, 'regression-owner', 'owner@example.test', 'Owner',"
                + " CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) ON CONFLICT (id) DO NOTHING", OWNER);
    }
}
