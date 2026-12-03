package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.TestDatabase;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class OwnershipMigrationTests {
    @Test
    void upgradePreservesUnownedRowsAndScopesKeysByOwner() throws Exception {
        try (var database = new TestDatabase()) {
            Flyway.configure().dataSource(database.url(), database.username(), database.password())
                    .target("2").load().migrate();
            try (var connection = database.schemaConnection(); var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO dialogue_history VALUES ('legacy', CURRENT_TIMESTAMP,"
                        + " 'topic', 'phrase', 'scenario', '[]')");
                sql.executeUpdate("INSERT INTO dialogue_generation_request VALUES ('legacy', 'same',"
                        + " 'scenario', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,"
                        + " 'token', 'succeeded', 'legacy', '{}')");
            }
            var flyway = Flyway.configure()
                    .dataSource(database.url(), database.username(), database.password()).load();
            assertEquals(1, flyway.migrate().migrationsExecuted);
            assertEquals(0, flyway.migrate().migrationsExecuted);
            try (var connection = database.schemaConnection(); var sql = connection.createStatement()) {
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM dialogue_history"
                        + " WHERE owner_user_id IS NULL AND id='legacy'")) {
                    assertTrue(rows.next());
                    assertEquals(1, rows.getInt(1));
                }
                for (String owner : new String[] {"a", "b"}) {
                    sql.executeUpdate("INSERT INTO app_user VALUES ('" + owner + "', '" + owner
                            + "', 'test@example.test', 'Test', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
                    sql.executeUpdate(request(owner, owner));
                }
                assertThrows(SQLException.class, () -> sql.executeUpdate(request("duplicate", "a")));
                assertThrows(SQLException.class, () -> sql.executeUpdate(request("invalid", "missing")));
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM dialogue_generation_request")) {
                    assertTrue(rows.next());
                    assertEquals(3, rows.getInt(1));
                }
            }
        }
    }

    private String request(String id, String owner) {
        return "INSERT INTO dialogue_generation_request (id, idempotency_key, scenario, reserved_at,"
                + " daily_period_start, weekly_period_start, attempt_token, state, owner_user_id) VALUES ('"
                + id + "', 'same', 's', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,"
                + " 'token', 'reserved', '" + owner + "')";
    }
}
