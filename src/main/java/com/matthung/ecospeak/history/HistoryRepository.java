package com.matthung.ecospeak.history;

import com.matthung.ecospeak.dto.DialogueResponse;
import com.matthung.ecospeak.entity.DialogueHistoryEntity;
import com.matthung.ecospeak.repository.DialogueHistoryJpaRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class HistoryRepository {
    private final DialogueHistoryJpaRepository repository;

    public HistoryRepository(DialogueHistoryJpaRepository repository) {
        this.repository = repository;
    }

    public void insert(
            String owner, UUID id, Instant time, String scenario,
            DialogueResponse response, String json) {
        var row = new DialogueHistoryEntity();
        row.setId(id.toString());
        row.setOwnerUserId(java.util.Objects.requireNonNull(owner));
        row.setCreatedTime(time.truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC));
        row.setTopic(response.getTopic());
        row.setTargetPhrase(response.getTargetPhrase());
        row.setScenario(scenario);
        row.setDialogues(json);
        repository.saveAndFlush(row);
    }

    public List<UUID> trim(String owner) {
        var rows = repository.findByOwnerUserIdOrderByCreatedTimeDescIdDesc(owner);
        var removed = rows.stream().skip(10).toList();
        repository.deleteAll(removed);
        return removed.stream().map(row -> UUID.fromString(row.getId())).toList();
    }

    public List<UUID> deleteExpired(Instant cutoff) {
        var removed = repository.findAllByOrderByCreatedTimeDescIdDesc().stream()
                .filter(row -> !row.getCreatedTime().toInstant().isAfter(cutoff))
                .toList();
        repository.deleteAll(removed);
        return removed.stream().map(row -> UUID.fromString(row.getId())).toList();
    }

    public List<HistorySummary> list(String owner) {
        return summaries(repository.findByOwnerUserIdOrderByCreatedTimeDescIdDesc(owner));
    }

    /** Internal cache reconciliation only. Never expose through an account-facing API. */
    public List<HistorySummary> list() {
        return summaries(repository.findAllByOrderByCreatedTimeDescIdDesc());
    }

    private List<HistorySummary> summaries(List<DialogueHistoryEntity> rows) {
        return rows.stream()
                .map(value -> new HistorySummary(
                        UUID.fromString(value.getId()),
                        value.getCreatedTime().toInstant(),
                        value.getTopic()))
                .toList();
    }

    public Optional<StoredDialogue> find(String owner, UUID id) {
        return stored(repository.findByIdAndOwnerUserId(id.toString(), owner));
    }

    private Optional<StoredDialogue> stored(Optional<DialogueHistoryEntity> row) {
        return row.map(value -> new StoredDialogue(
                UUID.fromString(value.getId()),
                value.getCreatedTime().toInstant(),
                value.getTopic(),
                value.getTargetPhrase(),
                value.getScenario(),
                value.getDialogues()));
    }

    public record StoredDialogue(
            UUID id, Instant time, String topic, String phrase, String scenario, String json) {
    }
}
