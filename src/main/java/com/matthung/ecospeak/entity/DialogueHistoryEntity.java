package com.matthung.ecospeak.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "dialogue_history")
@Getter
@Setter
public class DialogueHistoryEntity {
    @Id
    private String id;

    @Column(name = "owner_user_id", length = 36)
    private String ownerUserId;

    @Column(name = "created_time")
    private OffsetDateTime createdTime;

    @Column(columnDefinition = "TEXT")
    private String topic;

    @Column(name = "target_phrase", columnDefinition = "TEXT")
    private String targetPhrase;

    @Column(columnDefinition = "TEXT")
    private String scenario;

    @Column(columnDefinition = "TEXT")
    private String dialogues;
}
