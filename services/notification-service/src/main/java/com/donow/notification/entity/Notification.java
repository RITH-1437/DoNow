package com.donow.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "notifications",
        indexes = {
                @Index(name = "idx_notifications_recipient_read_created",
                        columnList = "recipient_id, is_read, created_at"),
                @Index(name = "idx_notifications_created", columnList = "created_at")
        }
)
public class Notification {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "recipient_id", length = 36, nullable = false, updatable = false)
    private UUID recipientId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "actor_id", length = 36, updatable = false)
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", length = 32, nullable = false, updatable = false)
    private NotificationType type;

    @Column(name = "title", length = 160, nullable = false)
    private String title;

    @Column(name = "message", length = 500, nullable = false)
    private String message;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "project_id", length = 36)
    private UUID projectId;

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "task_id", length = 36)
    private UUID taskId;

    @Column(name = "dedupe_key", length = 160, unique = true)
    private String dedupeKey;

    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
        // for JPA
    }

    public Notification(UUID id,
                        UUID recipientId,
                        UUID actorId,
                        NotificationType type,
                        String title,
                        String message,
                        UUID projectId,
                        UUID taskId,
                        String dedupeKey) {
        this.id = id;
        this.recipientId = recipientId;
        this.actorId = actorId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.projectId = projectId;
        this.taskId = taskId;
        this.dedupeKey = dedupeKey;
        this.read = false;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public void markRead(Instant at) {
        if (!this.read) {
            this.read = true;
            this.readAt = at;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public UUID getTaskId() {
        return taskId;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
