package com.matthung.ecospeak.history;

import static com.matthung.ecospeak.TestUsers.OWNER;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.EcospeakApplication;
import com.matthung.ecospeak.TestDatabase;
import com.matthung.ecospeak.auth.AccountService;
import com.matthung.ecospeak.auth.AppUserRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

class HistoryLifetimeTests {
    @Test
    void localContextRestartRetainsHistoryUuidAndAccount() throws Exception {
        try (var database = new TestDatabase()) {
            UUID id;
            String accountId;
            try (var first = start(database)) {
                com.matthung.ecospeak.TestUsers.ensure(first.getBean(org.springframework.jdbc.core.JdbcTemplate.class));
                id = first.getBean(HistoryService.class).save(OWNER, "scenario",
                        HistoryIntegrationTests.content("durable topic"), Instant.now());
                accountId = first.getBean(AccountService.class)
                        .register("durable-subject", "test@example.test", "Name", null).getId();
            }
            try (var restarted = start(database)) {
                var history = restarted.getBean(HistoryService.class);
                assertTrue(history.find(OWNER, id).isPresent());
                assertEquals(1, history.list().size());
                assertTrue(restarted.getBean(AppUserRepository.class).findById(accountId).isPresent());
            }
        }
    }

    private ConfigurableApplicationContext start(TestDatabase database) {
        return new SpringApplicationBuilder(EcospeakApplication.class)
                .web(WebApplicationType.NONE).profiles("local").run(database.arguments());
    }
}
