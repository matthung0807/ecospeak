package com.matthung.ecospeak.history;

import com.matthung.ecospeak.auth.AppUserRepository;
import com.matthung.ecospeak.dto.DialogueResponse;
import com.matthung.ecospeak.repository.DialogueQuotaLockRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HistoryTransaction {
    private final HistoryRepository repository;
    private final AppUserRepository accounts;
    private final DialogueQuotaLockRepository locks;

    public HistoryTransaction(
            HistoryRepository repository, DialogueQuotaLockRepository locks,
            AppUserRepository accounts) {
        this.repository = repository;
        this.locks = locks;
        this.accounts = accounts;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public List<UUID> save(
            String owner,
            UUID id,
            Instant time,
            String scenario,
            DialogueResponse response,
            String json,
            Consumer<UUID> beforeCommit) {
        accounts.lockAccount(owner).orElseThrow(
                () -> new IllegalStateException("Account missing"));
        repository.insert(owner, id, time, scenario, response, json);
        var removed = repository.trim(owner);
        beforeCommit.accept(id);
        return removed;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public List<UUID> deleteExpired(Instant cutoff) {
        lock();
        return repository.deleteExpired(cutoff);
    }

    private void lock() {
        locks.lockRow().orElseThrow(() -> new IllegalStateException("Quota lock row missing"));
    }
}
