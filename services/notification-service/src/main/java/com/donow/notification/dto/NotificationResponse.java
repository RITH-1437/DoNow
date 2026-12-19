package com.donow.notification.dto;

import com.donow.notification.entity.Notification;
import com.donow.notification.entity.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID recipientId,
        UUID actorId,
        NotificationType type,
        String title,
        String message,
        UUID projectId,
        UUID taskId,
        boolean read,
        Instant readAt,
        Instant createdAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getRecipientId(),
                n.getActorId(),
                n.getType(),
                n.getTitle(),
                n.getMessage(),
                n.getProjectId(),
                n.getTaskId(),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt());
    }
}
