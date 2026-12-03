package com.matthung.ecospeak.history;

import static com.matthung.ecospeak.TestUsers.OWNER;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.EcospeakApplication;
import com.matthung.ecospeak.quota.QuotaService;
import com.matthung.ecospeak.TestDatabase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

class PostgresqlRestartIntegrationTests {
    @Test
    void historyQuotaReservationsAndReplaySurviveRestart() throws Exception {
        try (var database = new TestDatabase()) {
            UUID saved;
            try (var first = start(database)) {
                com.matthung.ecospeak.TestUsers.ensure(first.getBean(org.springframework.jdbc.core.JdbcTemplate.class));
                var quota = first.getBean(QuotaService.class);
                var history = first.getBean(HistoryService.class);
                var attempt = quota.admit(OWNER, "completed", "scenario").attempt();
                saved = history.save(OWNER, "scenario", HistoryIntegrationTests.content("topic"),
                        Instant.now(), id -> quota.finalizeAttempt(attempt, id, "snapshot"));
                assertEquals("reserved", quota.admit(OWNER, "pending", "scenario").outcome());
            }
            try (var second = start(database)) {
                var quota = second.getBean(QuotaService.class);
                var history = second.getBean(HistoryService.class);
                assertTrue(history.find(OWNER, saved).isPresent());
                assertEquals(1, quota.snapshot(OWNER).daily().used());
                assertEquals(1, quota.snapshot(OWNER).daily().reserved());
                assertEquals("snapshot", quota.admit(OWNER, "completed", "scenario").responseSnapshot());
                assertEquals("generation_in_progress", quota.admit(OWNER, "pending", "scenario").outcome());
                history.deleteExpired(Instant.now().plusSeconds(1));
                assertTrue(history.find(OWNER, saved).isEmpty());
                assertEquals("snapshot", quota.admit(OWNER, "completed", "scenario").responseSnapshot());
                assertEquals(1, quota.snapshot(OWNER).daily().used());
                assertEquals(1, quota.snapshot(OWNER).daily().reserved());
            }
        }
    }

    private ConfigurableApplicationContext start(TestDatabase database) {
        return new SpringApplicationBuilder(EcospeakApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .run(database.arguments());
    }
}
