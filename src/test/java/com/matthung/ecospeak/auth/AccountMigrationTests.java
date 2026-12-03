package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import com.matthung.ecospeak.TestDatabase;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class AccountMigrationTests {
    @Test
    void postgresqlUpgradePreservesExistingDataAndConstrainsSubject() throws Exception {
        try (var database = new TestDatabase(); var connection = database.schemaConnection()) {
            verifyUpgrade(connection, database.schema());
        }
    }

    private void verifyUpgrade(Connection connection, String schema) throws Exception {
        Flyway.configure().dataSource(new SingleConnectionDataSource(connection, true)).defaultSchema(schema)
                .schemas(schema).target("1").load().migrate();
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO dialogue_history VALUES ('history', CURRENT_TIMESTAMP,"
                    + " 'topic', 'phrase', 'scenario', '[]')");
            sql.executeUpdate("INSERT INTO dialogue_generation_request VALUES ('request', 'key',"
                    + " 'scenario', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,"
                    + " 'attempt', 'succeeded', 'history', '{}')");
            var flyway = Flyway.configure().dataSource(new SingleConnectionDataSource(connection, true))
                    .defaultSchema(schema).schemas(schema).load();
            assertEquals(2, flyway.migrate().migrationsExecuted);
            assertEquals(0, flyway.migrate().migrationsExecuted);
            try (var rows = sql.executeQuery("SELECT h.topic, r.response_snapshot, l.id"
                    + " FROM dialogue_history h, dialogue_generation_request r, dialogue_quota_lock l")) {
                assertTrue(rows.next());
                assertEquals("topic", rows.getString(1));
                assertEquals("{}", rows.getString(2));
                assertEquals(1, rows.getInt(3));
            }
            sql.executeUpdate(insert("one", "Subject"));
            assertThrows(SQLException.class, () -> sql.executeUpdate(insert("two", "Subject")));
            sql.executeUpdate(insert("two", "subject"));
            try (var rows = sql.executeQuery("SELECT COUNT(*) FROM app_user")) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt(1));
            }
        }
    }

    private String insert(String id, String subject) {
        return "INSERT INTO app_user VALUES ('" + id + "', '" + subject
                + "', 'same@example.test', 'Name', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)";
    }
}
