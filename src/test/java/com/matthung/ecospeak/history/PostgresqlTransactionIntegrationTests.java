package com.matthung.ecospeak.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.quota.QuotaService;
import com.matthung.ecospeak.service.DialogueService;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("prod")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
class PostgresqlTransactionIntegrationTests {
    @Autowired
    HistoryTransaction history;

    @Autowired
    QuotaService quota;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    DialogueService dialogueService;

    @BeforeEach
    void clearDatabase() {
        jdbc.update("DELETE FROM dialogue_history");
        jdbc.update("DELETE FROM dialogue_generation_request");
    }

    @Test
    void independentWritersAndCleanupPreserveRetention() throws Exception {
        Instant now = Instant.parse("2026-11-20T00:00:00Z");
        try (var executor = Executors.newFixedThreadPool(6)) {
            var jobs = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 20; i++) {
                Instant time = now.plusSeconds(i);
                jobs.add(executor.submit(() -> history.save(
                        UUID.randomUUID(), time, "scenario", HistoryIntegrationTests.content("topic"),
                        "[]", id -> {})));
            }
            jobs.add(executor.submit(() -> history.deleteExpired(now.minusSeconds(1))));
            for (var job : jobs) {
                job.get(30, TimeUnit.SECONDS);
            }
        }
        assertEquals(10, jdbc.queryForObject("SELECT COUNT(*) FROM dialogue_history", Integer.class));
    }

    @Test
    void finalizationAndHistoryRollbackTogether() {
        var attempt = quota.admit("rollback", "scenario").attempt();
        UUID id = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> history.save(
                id, Instant.now(), "scenario", HistoryIntegrationTests.content("topic"), "[]",
                saved -> {
                    quota.finalizeAttempt(attempt, saved, "snapshot");
                    throw new IllegalStateException("rollback");
                }));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM dialogue_history", Integer.class));
        assertEquals("generation_in_progress", quota.admit("rollback", "scenario").outcome());
        assertEquals(1, quota.snapshot().daily().reserved());
    }

    @Test
    void schemaPreservesLongTextKeysConstraintsAndIndexes() {
        String id = UUID.randomUUID().toString();
        String text = "long text 漢字 ".repeat(1000);
        jdbc.update("INSERT INTO dialogue_history VALUES (?, CURRENT_TIMESTAMP, ?, ?, ?, ?)",
                id, text, text, text, text);
        assertEquals(text, jdbc.queryForObject(
                "SELECT dialogues FROM dialogue_history WHERE id = ?", String.class, id));
        assertEquals(id, UUID.fromString(id).toString());
        for (int i = 0; i < 2; i++) {
            assertEquals("reserved", quota.admit(null, "scenario").outcome());
        }
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE dialogue_generation_request SET state = 'invalid'"));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO dialogue_quota_lock (id) VALUES (2)"));
        var indexes = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = current_schema()", String.class);
        assertTrue(indexes.containsAll(java.util.List.of(
                "dialogue_history_order", "dialogue_generation_daily", "dialogue_generation_weekly")));
    }
}
