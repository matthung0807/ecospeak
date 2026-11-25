package com.matthung.ecospeak.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.EcospeakApplication;
import com.matthung.ecospeak.quota.QuotaService;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.*")
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
class PostgresqlRestartIntegrationTests {
    @Test
    void historyQuotaReservationsAndReplaySurviveRestart() throws Exception {
        String url = System.getenv("DB_URL");
        String schema = "restart_test_" + UUID.randomUUID().toString().replace("-", "");
        String separator = url.contains("?") ? "&" : "?";
        String schemaUrl = url + separator + "currentSchema=" + schema;
        try (var connection = DriverManager.getConnection(
                url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
                var sql = connection.createStatement()) {
            try {
                sql.execute("CREATE SCHEMA " + schema);
                UUID saved;
                try (var first = start(schemaUrl)) {
                    var quota = first.getBean(QuotaService.class);
                    var history = first.getBean(HistoryService.class);
                    var attempt = quota.admit("completed", "scenario").attempt();
                    saved = history.save("scenario", HistoryIntegrationTests.content("topic"),
                            Instant.now(), id -> quota.finalizeAttempt(attempt, id, "snapshot"));
                    assertEquals("reserved", quota.admit("pending", "scenario").outcome());
                }
                try (var second = start(schemaUrl)) {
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
            } finally {
                sql.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    private ConfigurableApplicationContext start(String url) {
        return new SpringApplicationBuilder(EcospeakApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .run("--spring.datasource.url=" + url, "--openai.api-key=test");
    }
}
