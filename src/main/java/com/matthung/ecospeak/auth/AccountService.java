package com.matthung.ecospeak.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AccountService {
    private static final int MAX_REGISTERED_USERS = 10;
    // Dedicated to account admission; shared by every instance using this database.
    private static final long REGISTRATION_LOCK_KEY = 0x45434F41434354L;
    private final AppUserRepository repository;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public AccountService(AppUserRepository repository, PlatformTransactionManager manager,
            JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /** Called only with the claims returned by the validated OIDC user service. */
    public AppUser register(String subject, String email, String name, String picture) {
        if (subject == null || subject.isBlank() || subject.length() > 255
                || email == null || email.isBlank()) {
            throw new IllegalArgumentException("Required identity claims are missing or invalid");
        }
        try {
            return transaction.execute(status -> refresh(subject, email, name, picture, true));
        } catch (DataIntegrityViolationException conflict) {
            // The failed insertion has rolled back before a new transaction begins.
            return transaction.execute(status -> refresh(subject, email, name, picture, false));
        }
    }

    private AppUser refresh(String subject, String email, String name, String picture,
            boolean allowInsert) {
        jdbc.query("SELECT pg_advisory_xact_lock(?)", result -> {
            // The lock is held by this transaction until commit or rollback.
        }, REGISTRATION_LOCK_KEY);
        var existing = repository.findByGoogleSubject(subject);
        var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        AppUser user;
        if (existing.isPresent()) {
            user = existing.get();
        } else {
            if (!allowInsert) {
                throw new IllegalStateException("Account could not be recovered after insert conflict");
            }
            if (repository.count() >= MAX_REGISTERED_USERS) {
                throw new RegistrationFullException();
            }
            user = new AppUser();
            user.setId(UUID.randomUUID().toString());
            user.setGoogleSubject(subject);
            user.setCreatedAt(now);
        }
        user.setEmail(email);
        user.setDisplayName(name == null || name.isBlank() ? email : name);
        user.setProfilePictureUrl(picture == null || picture.isBlank() ? null : picture);
        user.setLastLoginAt(now);
        return repository.saveAndFlush(user);
    }
}
