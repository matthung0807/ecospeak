package com.matthung.ecospeak.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.matthung.ecospeak.entity.DialogueHistoryEntity;
import com.matthung.ecospeak.repository.DialogueHistoryJpaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

class HistoryCleanupTests {
    @Test
    void selectsOnlyRecordsAtOrBeforeCutoff() {
        var jpa = mock(DialogueHistoryJpaRepository.class);
        var cutoff = Instant.parse("2026-11-16T12:00:00Z");
        var old = row(cutoff.minusSeconds(1));
        var boundary = row(cutoff);
        var newer = row(cutoff.plusSeconds(1));
        when(jpa.findAllByOrderByCreatedTimeDescIdDesc()).thenReturn(List.of(newer, boundary, old));

        var removed = new HistoryRepository(jpa).deleteExpired(cutoff);

        assertEquals(List.of(UUID.fromString(boundary.getId()), UUID.fromString(old.getId())), removed);
        verify(jpa).deleteAll(List.of(boundary, old));
    }

    @Test
    void usesSevenElapsedDaysAndCanRetryAfterFailure() throws Exception {
        var history = mock(HistoryService.class);
        var now = Instant.parse("2026-11-23T12:00:00Z");
        var cutoff = now.minusSeconds(7 * 24 * 60 * 60);
        var cleanup = new HistoryCleanup(history, Clock.fixed(now, ZoneOffset.UTC));
        doThrow(new IllegalStateException()).doNothing().when(history).deleteExpired(cutoff);

        assertThrows(IllegalStateException.class, cleanup::clean);
        cleanup.clean();
        verify(history, org.mockito.Mockito.times(2)).deleteExpired(cutoff);
        assertEquals(3600000, HistoryCleanup.class.getMethod("clean").getAnnotation(Scheduled.class).fixedDelay());
    }

    private DialogueHistoryEntity row(Instant time) {
        var row = new DialogueHistoryEntity();
        row.setId(UUID.randomUUID().toString());
        row.setCreatedTime(time.atOffset(ZoneOffset.UTC));
        return row;
    }
}
