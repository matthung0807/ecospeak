package com.matthung.ecospeak.repository;

import com.matthung.ecospeak.entity.DialogueGenerationRequestEntity;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DialogueGenerationRequestRepository
        extends JpaRepository<DialogueGenerationRequestEntity, String> {
    Optional<DialogueGenerationRequestEntity> findByOwnerUserIdAndIdempotencyKey(
            String ownerUserId, String key);

    long countByOwnerUserIdAndDailyPeriodStartAndState(
            String ownerUserId, OffsetDateTime start, String state);

    long countByOwnerUserIdAndWeeklyPeriodStartAndState(
            String ownerUserId, OffsetDateTime start, String state);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value =
                    "UPDATE dialogue_generation_request SET state='failed' "
                            + "WHERE owner_user_id=:owner AND id=:id"
                            + " AND attempt_token=:token AND state='reserved'",
            nativeQuery = true)
    int release(@Param("owner") String owner, @Param("id") String id, @Param("token") String token);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            value =
                    "UPDATE dialogue_generation_request SET state='succeeded',"
                        + " history_id=:historyId, response_snapshot=:snapshot"
                            + " WHERE owner_user_id=:owner AND id=:id AND"
                        + " attempt_token=:token AND state='reserved'",
            nativeQuery = true)
    int finalizeAttempt(
            @Param("owner") String owner,
            @Param("id") String id,
            @Param("token") String token,
            @Param("historyId") String historyId,
            @Param("snapshot") String snapshot);
}
