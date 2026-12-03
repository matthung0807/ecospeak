package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.matthung.ecospeak.EcospeakApplication;
import com.matthung.ecospeak.TestDatabase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

class PostgresqlAccountTests {
    @Test
    void concurrentRegistrationAndRestartRetainOneDurableIdentity() throws Exception {
        try (var database = new TestDatabase()) {
            String id;
            Instant created;
            Instant login;
            try (var context = start(database)) {
                var accounts = context.getBean(AccountService.class);
                try (var executor = Executors.newFixedThreadPool(8)) {
                    var calls = new ArrayList<Callable<AppUser>>();
                    for (int i = 0; i < 8; i++) {
                        calls.add(() -> accounts.register("stable-subject", "test@example.test", null, null));
                    }
                    var results = executor.invokeAll(calls);
                    id = results.getFirst().get().getId();
                    for (var result : results) {
                        assertEquals(id, result.get().getId());
                    }
                }
                var user = context.getBean(AppUserRepository.class).findById(id).orElseThrow();
                created = user.getCreatedAt();
                login = user.getLastLoginAt();
            }
            try (var context = start(database)) {
                var repository = context.getBean(AppUserRepository.class);
                assertEquals(id, repository.findByGoogleSubject("stable-subject").orElseThrow().getId());
                var user = context.getBean(AccountService.class)
                        .register("stable-subject", "updated@example.test", "Updated", null);
                assertEquals(id, user.getId());
                assertEquals(created, user.getCreatedAt());
                assertTrue(user.getLastLoginAt().isAfter(login));
                assertEquals(1, repository.count());
            }
        }
    }

    private ConfigurableApplicationContext start(TestDatabase database) {
        return new SpringApplicationBuilder(EcospeakApplication.class)
                .web(WebApplicationType.NONE).profiles("local-auth")
                .run(database.arguments());
    }
}
