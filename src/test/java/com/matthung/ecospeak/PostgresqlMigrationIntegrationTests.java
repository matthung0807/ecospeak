package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class PostgresqlMigrationIntegrationTests {
    @Test
    @EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
    void migratesOnceAndRejectsUnmanagedSchema() throws Exception {
        String schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("DB_URL");
        String username = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        try (var connection = DriverManager.getConnection(url, username, password);
                var sql = connection.createStatement()) {
            try {
                sql.execute("CREATE SCHEMA " + schema);
                var flyway = Flyway.configure()
                        .dataSource(url, username, password)
                        .defaultSchema(schema)
                        .schemas(schema)
                        .load();
                assertEquals(1, flyway.migrate().migrationsExecuted);
                assertEquals(0, flyway.migrate().migrationsExecuted);
                sql.execute("CREATE SCHEMA " + schema + "_unmanaged");
                sql.execute("CREATE TABLE " + schema + "_unmanaged.existing (id INTEGER)");
                var unmanaged = Flyway.configure()
                        .dataSource(url, username, password)
                        .defaultSchema(schema + "_unmanaged")
                        .schemas(schema + "_unmanaged")
                        .load();
                assertThrows(FlywayException.class, unmanaged::migrate);
            } finally {
                sql.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
                sql.execute("DROP SCHEMA IF EXISTS " + schema + "_unmanaged CASCADE");
            }
        }
    }

    @Test
    void migratesH2Once() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID();
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            var flyway = Flyway.configure().dataSource(url, "sa", "").load();
            assertEquals(1, flyway.migrate().migrationsExecuted);
            assertEquals(0, flyway.migrate().migrationsExecuted);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
    void productionValidationRejectsAnIncompatibleSchema() throws Exception {
        String schema = "validation_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("DB_URL");
        String username = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        try (var connection = DriverManager.getConnection(url, username, password);
                var sql = connection.createStatement()) {
            try {
                sql.execute("CREATE SCHEMA " + schema);
                Flyway.configure().dataSource(url, username, password)
                        .defaultSchema(schema).schemas(schema).load().migrate();
                sql.execute("ALTER TABLE " + schema + ".dialogue_history DROP COLUMN topic");
                String separator = url.contains("?") ? "&" : "?";
                String schemaUrl = url + separator + "currentSchema=" + schema;
                var failure = assertThrows(Exception.class, () -> new SpringApplicationBuilder(EcospeakApplication.class)
                        .web(WebApplicationType.NONE)
                        .profiles("prod")
                        .run("--spring.datasource.url=" + schemaUrl));
                Throwable cause = failure;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause.getMessage().contains("topic"));
            } finally {
                sql.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }
}
