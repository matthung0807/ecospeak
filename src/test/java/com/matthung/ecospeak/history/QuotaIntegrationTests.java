package com.matthung.ecospeak.history;

import static com.matthung.ecospeak.TestUsers.OWNER;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.matthung.ecospeak.quota.QuotaCalendar;
import com.matthung.ecospeak.quota.QuotaService;
import com.matthung.ecospeak.quota.QuotaTransaction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class QuotaIntegrationTests {
    @Autowired
    QuotaService quota;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager manager;
    @Autowired
    QuotaCalendar calendar;
    @MockitoBean
    Clock clock;
    @MockitoSpyBean
    QuotaTransaction transaction;

    @BeforeEach
    void setup() {
        com.matthung.ecospeak.TestUsers.ensure(jdbc);
        jdbc.update("DELETE FROM dialogue_generation_request");
        when(clock.instant()).thenReturn(Instant.parse("2026-11-15T15:59:59Z"));
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Test
    void reservationRetryFencingAndCalendarCharging() {
        var first = quota.admit(OWNER, "key", "scenario");
        assertEquals("generation_in_progress", quota.admit(OWNER, "key", "scenario").outcome());
        assertEquals("idempotency_conflict", quota.admit(OWNER, "key", "other").outcome());
        assertEquals(1, quota.snapshot(OWNER).daily().reserved());
        quota.release(first.attempt());
        var second = quota.admit(OWNER, "key", "scenario");
        quota.release(first.attempt());
        assertEquals(1, quota.snapshot(OWNER).daily().reserved());
        when(clock.instant()).thenReturn(Instant.parse("2026-11-15T16:00:00Z"));
        assertEquals(0, quota.snapshot(OWNER).daily().reserved());
        assertEquals(0, quota.snapshot(OWNER).weekly().reserved());
        quota.release(second.attempt());
    }

    @Test
    void simultaneousFinalSlotIsReservedOnce() throws Exception {
        quota.admit(OWNER, null, "first");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> quota.admit(OWNER, null, "a"));
            var b = pool.submit(() -> quota.admit(OWNER, null, "b"));
            assertEquals(
                    java.util.Set.of("reserved", "dialogue_quota_exceeded"),
                    java.util.Set.of(a.get().outcome(), b.get().outcome()));
        }
        assertEquals(2, quota.snapshot(OWNER).daily().reserved());
    }

    @Test
    void finalizationIsFencedAndSuccessfulReplaySurvivesHistoryDeletion() {
        var first = quota.admit(OWNER, "key", "scenario");
        quota.release(first.attempt());
        var second = quota.admit(OWNER, "key", "scenario");
        var tx = new TransactionTemplate(manager);
        assertThrows(
                IllegalStateException.class,
                () -> tx.executeWithoutResult(
                        s -> quota.finalizeAttempt(
                                first.attempt(), UUID.randomUUID(), "old")));
        tx.executeWithoutResult(
                s -> quota.finalizeAttempt(second.attempt(), UUID.randomUUID(), "snapshot"));
        assertEquals(1, quota.snapshot(OWNER).daily().used());
        jdbc.update("DELETE FROM dialogue_history");
        assertEquals("snapshot", quota.admit(OWNER, "key", "scenario").responseSnapshot());
        assertEquals(1, quota.snapshot(OWNER).daily().used());
    }

    @Test
    void failedReleaseIsRetriedBeforeNextAdmission() {
        var first = quota.admit(OWNER, "key", "scenario");
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("offline"))
                .when(transaction).release(first.attempt());
        quota.release(first.attempt());
        var second = quota.admit(OWNER, "key", "scenario");
        assertEquals("reserved", second.outcome());
        assertNotEquals(first.attempt().token(), second.attempt().token());
        assertEquals(1, quota.snapshot(OWNER).daily().reserved());
    }

    @Test
    void admissionFailsWhenAccountIsMissing() {
        assertThrows(IllegalStateException.class, () -> quota.admit("missing", null, "scenario"));
    }

    @Test
    void dailyWeeklyAndBothExhaustionUseLaterReset() {
        var p = calendar.current();
        for (int i = 0; i < 10; i++) {
            Instant day = i < 2 ? p.dailyStart() : p.dailyStart().minusSeconds(86400);
            jdbc.update(
                    "INSERT INTO dialogue_generation_request (id, scenario, reserved_at,"
                            + " daily_period_start, weekly_period_start, attempt_token, state, owner_user_id) VALUES"
                            + " (?, 's', ?, ?, ?, ?, 'succeeded', '00000000-0000-0000-0000-000000000001')",
                    UUID.randomUUID().toString(),
                    p.capturedAt().atOffset(ZoneOffset.UTC),
                    day.atOffset(ZoneOffset.UTC),
                    p.weeklyStart().atOffset(ZoneOffset.UTC),
                    UUID.randomUUID().toString());
        }
        var both = quota.snapshot(OWNER);
        assertEquals(java.util.List.of("daily", "weekly"), both.exhaustedPeriods());
        assertEquals(p.weeklyReset(), both.nextAvailableAt());
        jdbc.update(
                "DELETE FROM dialogue_generation_request WHERE daily_period_start=?",
                p.dailyStart().atOffset(ZoneOffset.UTC));
        assertEquals(java.util.List.of(), quota.snapshot(OWNER).exhaustedPeriods());
        for (int i = 0; i < 2; i++) {
            quota.admit(OWNER, null, "new");
        }
        assertEquals(java.util.List.of("daily", "weekly"), quota.snapshot(OWNER).exhaustedPeriods());
        jdbc.update("DELETE FROM dialogue_generation_request WHERE state='reserved'");
        jdbc.update(
                "UPDATE dialogue_generation_request SET weekly_period_start=?",
                p.weeklyStart().minusSeconds(604800).atOffset(ZoneOffset.UTC));
        quota.admit(OWNER, null, "one");
        quota.admit(OWNER, null, "two");
        assertEquals(java.util.List.of("daily"), quota.snapshot(OWNER).exhaustedPeriods());
        jdbc.update(
                "UPDATE dialogue_generation_request SET daily_period_start=? WHERE"
                        + " state='reserved'",
                p.dailyStart().minusSeconds(86400).atOffset(ZoneOffset.UTC));
        for (int i = 0; i < 8; i++) {
            jdbc.update(
                    "INSERT INTO dialogue_generation_request (id, scenario, reserved_at,"
                            + " daily_period_start, weekly_period_start, attempt_token, state, owner_user_id) VALUES"
                            + " (?, 's', ?, ?, ?, ?, 'succeeded', '00000000-0000-0000-0000-000000000001')",
                    UUID.randomUUID().toString(),
                    p.capturedAt().atOffset(ZoneOffset.UTC),
                    p.dailyStart().minusSeconds(86400).atOffset(ZoneOffset.UTC),
                    p.weeklyStart().atOffset(ZoneOffset.UTC),
                    UUID.randomUUID().toString());
        }
        assertEquals(java.util.List.of("weekly"), quota.snapshot(OWNER).exhaustedPeriods());
    }
    @Autowired
    com.matthung.ecospeak.auth.AccountService accounts;

    @Test
    void accountsAndIndependentServiceInstancesHaveSeparateAllowanceAndKeys() throws Exception {
        String other = accounts.register("quota-b", "b@example.test", "B", null).getId();
        var secondInstance = new QuotaService(transaction, calendar);
        var first = quota.admit(OWNER, "shared", "A");
        var second = secondInstance.admit(other, "shared", "B");
        assertEquals("reserved", second.outcome());
        assertNotEquals(first.attempt().id(), second.attempt().id());
        quota.admit(OWNER, null, "final");
        assertEquals("dialogue_quota_exceeded", quota.admit(OWNER, null, "blocked").outcome());
        assertEquals(1, secondInstance.snapshot(other).daily().remaining());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> quota.admit(other, null, "one"));
            var b = pool.submit(() -> secondInstance.admit(other, null, "two"));
            assertEquals(java.util.Set.of("reserved", "dialogue_quota_exceeded"),
                    java.util.Set.of(a.get().outcome(), b.get().outcome()));
        }
        var forged = new QuotaService.Attempt(other, first.attempt().id(), first.attempt().token());
        assertThrows(IllegalStateException.class, () -> quota.finalizeAttempt(
                forged, UUID.randomUUID(), "wrong owner"));
        quota.release(forged);
        assertEquals(2, quota.snapshot(OWNER).daily().reserved());
        transaction.snapshot(OWNER, java.util.Set.of(second.attempt()));
        assertEquals(2, quota.snapshot(other).daily().reserved());
    }

    @Test
    void completionChargesAdmissionPeriodsAndLegacyUsageIsExcluded() {
        var first = quota.admit(OWNER, "cross-boundary", "scenario");
        when(clock.instant()).thenReturn(Instant.parse("2026-11-15T16:00:00Z"));
        quota.finalizeAttempt(first.attempt(), UUID.randomUUID(), "snapshot");
        assertEquals(0, quota.snapshot(OWNER).daily().used());
        assertEquals(0, quota.snapshot(OWNER).weekly().used());
        when(clock.instant()).thenReturn(Instant.parse("2026-11-15T15:59:59Z"));
        assertEquals(1, quota.snapshot(OWNER).daily().used());
        jdbc.update("UPDATE dialogue_generation_request SET owner_user_id=NULL");
        assertEquals(0, quota.snapshot(OWNER).daily().used());
        assertEquals("reserved", quota.admit(OWNER, "cross-boundary", "new").outcome());
    }

}
