package com.matthung.ecospeak.history;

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
                var quota = first.getBean(QuotaService.class);
                var history = first.getBean(HistoryService.class);
                var attempt = quota.admit("completed", "scenario").attempt();
                saved = history.save("scenario", HistoryIntegrationTests.content("topic"),
                        Instant.now(), id -> quota.finalizeAttempt(attempt, id, "snapshot"));
                assertEquals("reserved", quota.admit("pending", "scenario").outcome());
            }
            try (var second = start(database)) {
                var quota = second.getBean(QuotaService.class);
                var history = second.getBean(HistoryService.class);
                assertTrue(history.find(saved).isPresent());
                assertEquals(1, quota.snapshot().daily().used());
                assertEquals(1, quota.snapshot().daily().reserved());
                assertEquals("snapshot", quota.admit("completed", "scenario").responseSnapshot());
                assertEquals("generation_in_progress", quota.admit("pending", "scenario").outcome());
                history.deleteExpired(Instant.now().plusSeconds(1));
                assertTrue(history.find(saved).isEmpty());
                assertEquals("snapshot", quota.admit("completed", "scenario").responseSnapshot());
                assertEquals(1, quota.snapshot().daily().used());
                assertEquals(1, quota.snapshot().daily().reserved());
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
