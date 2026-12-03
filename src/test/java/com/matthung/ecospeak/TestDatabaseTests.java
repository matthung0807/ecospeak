package com.matthung.ecospeak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TestDatabaseTests {
    @Test
    void missingSettingsExplainPrerequisitesAndDevelopmentDatabaseIsRejected() {
        var failure = assertThrows(IllegalStateException.class, () -> TestDatabase.settings(Map.of()));
        assertTrue(failure.getMessage().contains("TEST_DB_URL"));
        assertTrue(failure.getMessage().contains("Compose postgres-test"));
        assertThrows(IllegalStateException.class, () -> TestDatabase.settings(Map.of(
                "TEST_DB_URL", "jdbc:postgresql://localhost:5432/ecospeak",
                "TEST_DB_USERNAME", "ecospeak", "TEST_DB_PASSWORD", "development")));
    }

    @Test
    void cleanupDropsOnlyOwnedSchemaAndAnotherOwnerCanReconnect() throws Exception {
        try (var retained = new TestDatabase()) {
            String removed;
            try (var disposable = new TestDatabase(); var connection = retained.schemaConnection();
                    var sql = connection.createStatement()) {
                removed = disposable.schema();
                sql.execute("CREATE TABLE sentinel (value text)");
                sql.execute("INSERT INTO sentinel VALUES ('retained')");
            }
            try (var connection = retained.schemaConnection(); var sql = connection.createStatement()) {
                try (var rows = sql.executeQuery("SELECT value FROM sentinel")) {
                    assertTrue(rows.next());
                    assertEquals("retained", rows.getString(1));
                }
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM pg_namespace WHERE nspname = '"
                        + removed + "'")) {
                    assertTrue(rows.next());
                    assertEquals(0, rows.getInt(1));
                }
            }
        }
    }
}
