package com.matthung.ecospeak.quota;

import com.matthung.ecospeak.entity.DialogueGenerationRequestEntity;
import com.matthung.ecospeak.repository.DialogueGenerationRequestRepository;
import com.matthung.ecospeak.auth.AppUserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuotaTransaction {
    private final DialogueGenerationRequestRepository requests;
    private final AppUserRepository locks;
    private final QuotaCalendar calendar;
    private final QuotaProperties properties;

    public QuotaTransaction(
            DialogueGenerationRequestRepository requests,
            AppUserRepository locks,
            QuotaCalendar calendar,
            QuotaProperties properties) {
        this.requests = requests;
        this.locks = locks;
        this.calendar = calendar;
        this.properties = properties;
    }

    private static OffsetDateTime sql(Instant time) {
        return time.truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private void cleanup(String owner, Set<QuotaService.Attempt> pending) {
        pending.stream()
                .filter(attempt -> owner.equals(attempt.owner()))
                .forEach(attempt -> requests.release(owner, attempt.id(), attempt.token()));
    }

    private void lock(String owner) {
        locks.lockAccount(Objects.requireNonNull(owner)).orElseThrow(
                () -> new IllegalStateException("Account missing"));
    }

    @Transactional
    public QuotaService.Admission admit(
            String owner, String key, String scenario, Set<QuotaService.Attempt> pending) {
        lock(owner);
        cleanup(owner, pending);
        var existing = key == null
                ? null
                : requests.findByOwnerUserIdAndIdempotencyKey(owner, key).orElse(null);
        if (existing != null) {
            if (!existing.getScenario().equals(scenario)) {
                return new QuotaService.Admission("idempotency_conflict", null, null, null);
            }
            if (existing.getState().equals("succeeded")) {
                return new QuotaService.Admission(
                        "replay", null, existing.getResponseSnapshot(), null);
            }
            if (existing.getState().equals("reserved")) {
                return new QuotaService.Admission("generation_in_progress", null, null, null);
            }
        }
        var periods = calendar.current();
        var snapshot = snapshotLocked(owner, periods);
        if (snapshot.nextAvailableAt() != null) {
            return new QuotaService.Admission("dialogue_quota_exceeded", null, null, snapshot);
        }
        var row = existing == null ? new DialogueGenerationRequestEntity() : existing;
        if (existing == null) {
            row.setId(UUID.randomUUID().toString());
            row.setOwnerUserId(owner);
            row.setIdempotencyKey(key);
            row.setScenario(scenario);
        }
        String token = UUID.randomUUID().toString();
        row.setReservedAt(sql(periods.capturedAt()));
        row.setDailyPeriodStart(sql(periods.dailyStart()));
        row.setWeeklyPeriodStart(sql(periods.weeklyStart()));
        row.setAttemptToken(token);
        row.setState("reserved");
        row.setHistoryId(null);
        row.setResponseSnapshot(null);
        requests.save(row);
        return new QuotaService.Admission(
                "reserved", new QuotaService.Attempt(owner, row.getId(), token), null, null);
    }

    @Transactional
    public QuotaService.Snapshot snapshot(String owner, Set<QuotaService.Attempt> pending) {
        lock(owner);
        cleanup(owner, pending);
        return snapshotLocked(owner, calendar.current());
    }

    private QuotaService.Snapshot snapshotLocked(String owner, QuotaCalendar.Periods p) {
        var daily = period(owner, p.dailyStart(), p.dailyReset(), properties.getDailyLimit(), true);
        var weekly = period(
                owner, p.weeklyStart(), p.weeklyReset(), properties.getWeeklyLimit(), false);
        Instant next = daily.remaining() == 0 ? daily.resetsAt() : null;
        if (weekly.remaining() == 0 && (next == null || weekly.resetsAt().isAfter(next))) {
            next = weekly.resetsAt();
        }
        return new QuotaService.Snapshot(
                properties.getTimezone(),
                daily,
                weekly,
                next,
                Stream.of(
                                daily.remaining() == 0 ? "daily" : null,
                                weekly.remaining() == 0 ? "weekly" : null)
                        .filter(Objects::nonNull)
                        .toList());
    }

    private QuotaService.Period period(
            String owner, Instant start, Instant reset, int limit, boolean daily) {
        int used =
                Math.toIntExact(
                        daily
                                ? requests.countByOwnerUserIdAndDailyPeriodStartAndState(
                                        owner, sql(start), "succeeded")
                                : requests.countByOwnerUserIdAndWeeklyPeriodStartAndState(
                                        owner, sql(start), "succeeded"));
        int reserved =
                Math.toIntExact(
                        daily
                                ? requests.countByOwnerUserIdAndDailyPeriodStartAndState(
                                        owner, sql(start), "reserved")
                                : requests.countByOwnerUserIdAndWeeklyPeriodStartAndState(
                                        owner, sql(start), "reserved"));
        return new QuotaService.Period(
                limit, used, reserved, Math.max(0, limit - used - reserved), reset);
    }

    @Transactional
    public void finalizeAttempt(QuotaService.Attempt attempt, UUID historyId, String snapshot) {
        lock(attempt.owner());
        if (requests.finalizeAttempt(
                attempt.owner(), attempt.id(), attempt.token(), historyId.toString(), snapshot) != 1) {
            throw new IllegalStateException("Reservation no longer active");
        }
    }

    @Transactional
    public void release(QuotaService.Attempt attempt) {
        lock(attempt.owner());
        requests.release(attempt.owner(), attempt.id(), attempt.token());
    }
}
