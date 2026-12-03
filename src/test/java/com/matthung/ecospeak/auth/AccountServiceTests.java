package com.matthung.ecospeak.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:accounts;DB_CLOSE_DELAY=0")
class AccountServiceTests {
    @Autowired
    AccountService accounts;

    @Autowired
    AppUserRepository repository;

    @Test
    void profilesUseSubjectRatherThanEmailAndPreserveIdentity() {
        String subject = UUID.randomUUID().toString();
        var first = accounts.register(subject, "first@example.test", null, null);
        UUID.fromString(first.getId());
        assertEquals("first@example.test", first.getDisplayName());
        assertNull(first.getProfilePictureUrl());
        var next = accounts.register(subject, "changed@example.test", "Changed", "https://example.test/a");
        assertEquals(first.getId(), next.getId());
        assertEquals(first.getCreatedAt(), next.getCreatedAt());
        assertTrue(!next.getLastLoginAt().isBefore(first.getLastLoginAt()));
        assertEquals("changed@example.test", next.getEmail());
        assertEquals("Changed", next.getDisplayName());
        assertEquals("https://example.test/a", next.getProfilePictureUrl());
        var other = accounts.register(subject + "-other", next.getEmail(), "Other", "");
        assertNotEquals(first.getId(), other.getId());
        assertNull(other.getProfilePictureUrl());
        var refreshed = accounts.register(subject, next.getEmail(), "", null);
        assertEquals(next.getEmail(), refreshed.getDisplayName());
        assertNull(refreshed.getProfilePictureUrl());
        long before = repository.count();
        assertThrows(IllegalArgumentException.class, () -> accounts.register("", "x", null, null));
        assertThrows(IllegalArgumentException.class, () -> accounts.register("sub", "", null, null));
        assertEquals(before, repository.count());
    }

    @Test
    void concurrentFirstLoginsResolveToOneAccount() throws Exception {
        String subject = UUID.randomUUID().toString();
        try (var executor = Executors.newFixedThreadPool(8)) {
            var calls = new ArrayList<Callable<String>>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> accounts.register(subject, "race@example.test", "Race", null).getId());
            }
            var results = executor.invokeAll(calls);
            String id = results.getFirst().get();
            for (var result : results) {
                assertEquals(id, result.get());
            }
            assertEquals(id, repository.findByGoogleSubject(subject).orElseThrow().getId());
        }
    }
}
