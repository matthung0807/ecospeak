package com.matthung.ecospeak.history;

import com.matthung.ecospeak.dto.DialogueLine;
import com.matthung.ecospeak.dto.DialogueResponse;
import com.matthung.ecospeak.service.DialogueValidation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
public class HistoryService {
    private final HistoryRepository repository;
    private final JsonMapper mapper;
    private final HistoryTransaction transaction;
    private final Object writerLock = new Object();
    private final java.util.List<java.util.function.Consumer<List<UUID>>> evictionListeners = new java.util.ArrayList<>();

    public HistoryService(
            HistoryRepository repository, JsonMapper mapper, HistoryTransaction transaction) {
        this.repository = repository;
        this.mapper = mapper;
        this.transaction = transaction;
    }

    public UUID save(String owner, String scenario, DialogueResponse response, Instant time) {
        return save(owner, scenario, response, time, id -> {
        });
    }

    public UUID save(
            String owner,
            String scenario,
            DialogueResponse response,
            Instant time,
            java.util.function.Consumer<UUID> beforeCommit) {
        java.util.Objects.requireNonNull(owner, "Owner is required");
        DialogueValidation.requireComplete(response);
        String json = mapper.writeValueAsString(response.getDialogue());
        UUID id = UUID.randomUUID();
        // Hold the lock through commit, not merely until the transactional method
        // returns.
        synchronized (writerLock) {
            List<UUID> evicted =
                    transaction.save(owner, id, time, scenario, response, json, beforeCommit);
            // Commit has succeeded. Cache cleanup must never change the outcome of a text
            // save.
            notifyEvictions(evicted);
        }
        return id;
    }

    public void deleteExpired(Instant cutoff) {
        synchronized (writerLock) {
            notifyEvictions(transaction.deleteExpired(cutoff));
        }
    }

    private void notifyEvictions(List<UUID> evicted) {
        if (evicted == null || evicted.isEmpty()) {
            return;
        }
        for (var listener : evictionListeners) {
            try {
                listener.accept(evicted);
            } catch (RuntimeException failure) {
                org.slf4j.LoggerFactory.getLogger(HistoryService.class)
                        .warn("Audio eviction cleanup deferred ({})", failure.getClass().getSimpleName());
            }
        }
    }

    public List<HistorySummary> list(String owner) {
        return repository.list(java.util.Objects.requireNonNull(owner));
    }

    /** Internal cache reconciliation only. */
    public List<HistorySummary> list() {
        return repository.list();
    }

    /**
     * Short lifecycle operations only: never make provider calls while holding this
     * lock.
     */
    public <T> T coordinated(java.util.function.Supplier<T> operation) {
        synchronized (writerLock) {
            return operation.get();
        }
    }

    public void onEviction(java.util.function.Consumer<List<UUID>> listener) {
        synchronized (writerLock) {
            evictionListeners.add(listener);
        }
    }

    public Optional<HistoryDetail> find(String owner, UUID id) {
        return repository
                .find(java.util.Objects.requireNonNull(owner), id)
                .map(
                        stored -> {
                            List<DialogueLine> lines = mapper.readValue(
                                    stored.json(),
                                    new TypeReference<List<DialogueLine>>() {
                                    });
                            var response = new DialogueResponse();
                            response.setTopic(stored.topic());
                            response.setTargetPhrase(stored.phrase());
                            response.setDialogue(lines);
                            DialogueValidation.requireComplete(response);
                            return new HistoryDetail(
                                    stored.id(),
                                    stored.time(),
                                    stored.topic(),
                                    stored.phrase(),
                                    stored.scenario(),
                                    lines);
                        });
    }
}
