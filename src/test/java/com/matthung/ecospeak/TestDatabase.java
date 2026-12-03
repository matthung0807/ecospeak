package com.matthung.ecospeak;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

/** Owns only uniquely allocated schemas in a dedicated test database. */
public final class TestDatabase implements AutoCloseable {
    private final String schema = "ecospeak_test_" + UUID.randomUUID().toString().replace("-", "");
    private final Map<String, String> settings;

    public TestDatabase() throws SQLException {
        settings = settings(System.getenv());
        try (var connection = connect(); var sql = connection.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
        }
    }

    public static Map<String, String> settings(Map<String, String> environment) {
        for (String name : new String[] {"TEST_DB_URL", "TEST_DB_USERNAME", "TEST_DB_PASSWORD"}) {
            if (environment.get(name) == null || environment.get(name).isBlank()) {
                throw new IllegalStateException(name + " is required. Start the Compose postgres-test service"
                        + " and export TEST_DB_URL, TEST_DB_USERNAME, TEST_DB_PASSWORD; see README.");
            }
        }
        String url = environment.get("TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://[^/]+/[a-zA-Z0-9_]+_test")) {
            throw new IllegalStateException("TEST_DB_URL must name a dedicated PostgreSQL database ending"
                    + " in _test without URL parameters; never use the development database.");
        }
        return Map.of("TEST_DB_URL", url, "TEST_DB_USERNAME", environment.get("TEST_DB_USERNAME"),
                "TEST_DB_PASSWORD", environment.get("TEST_DB_PASSWORD"));
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(baseUrl(), username(), password());
    }

    public Connection schemaConnection() throws SQLException {
        return DriverManager.getConnection(url(), username(), password());
    }

    public String baseUrl() {
        return settings.get("TEST_DB_URL");
    }

    public String url() {
        return baseUrl() + "?currentSchema=" + schema;
    }

    public String schema() {
        return schema;
    }

    public String username() {
        return settings.get("TEST_DB_USERNAME");
    }

    public String password() {
        return settings.get("TEST_DB_PASSWORD");
    }

    public String[] arguments() {
        return new String[] {"--spring.datasource.url=" + url(),
                "--spring.datasource.username=" + username(), "--spring.datasource.password=" + password(),
                "--DB_URL=" + url(), "--DB_USERNAME=" + username(), "--DB_PASSWORD=" + password(),
                "--openai.api-key=test"};
    }

    @Override
    public void close() throws SQLException {
        try (var connection = connect(); var sql = connection.createStatement()) {
            sql.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
