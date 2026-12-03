package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class PostgresqlMigrationIntegrationTests {
    @Test
    void migratesOnceAndRejectsUnmanagedSchema() throws Exception {
        try (var database = new TestDatabase(); var unmanagedDatabase = new TestDatabase()) {
            var flyway = Flyway.configure().dataSource(database.url(), database.username(), database.password())
                    .defaultSchema(database.schema()).load();
            assertEquals(3, flyway.migrate().migrationsExecuted);
            assertEquals(0, flyway.migrate().migrationsExecuted);
            flyway.validate();
            try (var connection = unmanagedDatabase.schemaConnection(); var sql = connection.createStatement()) {
                sql.execute("CREATE TABLE existing (id INTEGER)");
            }
            var unmanaged = Flyway.configure().dataSource(unmanagedDatabase.url(),
                    unmanagedDatabase.username(), unmanagedDatabase.password()).load();
            assertThrows(FlywayException.class, unmanaged::migrate);
        }
    }

    @Test
    void localValidationRejectsAnIncompatibleSchema() throws Exception {
        try (var database = new TestDatabase()) {
            Flyway.configure().dataSource(database.url(), database.username(), database.password()).load().migrate();
            try (var connection = database.schemaConnection(); var sql = connection.createStatement()) {
                sql.execute("ALTER TABLE dialogue_history DROP COLUMN topic");
            }
            var failure = assertThrows(Exception.class, () -> new SpringApplicationBuilder(EcospeakApplication.class)
                    .web(WebApplicationType.NONE).profiles("local").run(database.arguments()));
            Throwable cause = failure;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            assertTrue(cause.getMessage().contains("topic"));
        }
    }
}
