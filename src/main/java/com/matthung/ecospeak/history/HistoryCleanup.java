package com.matthung.ecospeak.history;

import java.time.Clock;
import java.time.Duration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HistoryCleanup {
    private final HistoryService history;
    private final Clock clock;

    public HistoryCleanup(HistoryService history, Clock clock) {
        this.history = history;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 3600000, initialDelay = 3600000)
    public void clean() {
        history.deleteExpired(clock.instant().minus(Duration.ofDays(7)));
    }
}
