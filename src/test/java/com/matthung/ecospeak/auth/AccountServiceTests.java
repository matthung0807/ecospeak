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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class AccountServiceTests {
    @Autowired
    AccountService accounts;

    @Autowired
    AppUserRepository repository;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void clearAccounts() {
        repository.deleteAll();
    }

    @Test
    void capacityAllowsTenthAndReturningUsersButRejectsEleventh() {
        fill(9);
        var tenth = accounts.register("tenth", "ten@example.test", "Ten", null);
        assertEquals(10, repository.count());
        assertThrows(RegistrationFullException.class,
                () -> accounts.register("eleventh", "eleven@example.test", null, null));
        var returning = accounts.register("tenth", "updated@example.test", "Updated", null);
        assertEquals(tenth.getId(), returning.getId());
        assertEquals(tenth.getCreatedAt(), returning.getCreatedAt());
        assertEquals("Updated", returning.getDisplayName());
        assertEquals(10, repository.count());
        var extra = new AppUser();
        extra.setId(UUID.randomUUID().toString());
        extra.setGoogleSubject("legacy-extra");
        extra.setEmail("legacy@example.test");
        extra.setDisplayName("Legacy");
        extra.setCreatedAt(java.time.Instant.now());
        extra.setLastLoginAt(java.time.Instant.now());
        repository.saveAndFlush(extra);
        assertEquals(tenth.getId(), accounts.register("tenth", "ten@example.test", null, null).getId());
        assertThrows(RegistrationFullException.class,
                () -> accounts.register("new", "new@example.test", null, null));
        assertEquals(11, repository.count());
    }

    private void fill(int count) {
        for (int i = 0; i < count; i++) {
            accounts.register("seed-" + i, "seed@example.test", null, null);
        }
    }

    @Test
    void failedInsertRollsBackAndReleasesFinalSlot() {
        fill(9);
        jdbc.execute("ALTER TABLE app_user ADD CONSTRAINT test_reject_subject CHECK (google_subject <> 'invalid')");
        try {
            assertThrows(IllegalStateException.class,
                    () -> accounts.register("invalid", "valid@example.test", null, null));
        } finally {
            jdbc.execute("ALTER TABLE app_user DROP CONSTRAINT test_reject_subject");
        }
        assertEquals(9, repository.count());
        accounts.register("valid", "valid@example.test", null, null);
        assertEquals(10, repository.count());
    }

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
        fill(9);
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
            assertEquals(10, repository.count());
        }
    }
}
