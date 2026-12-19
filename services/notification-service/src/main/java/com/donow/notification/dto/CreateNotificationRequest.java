package com.donow.notification.dto;

import com.donow.notification.entity.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateNotificationRequest(
        @NotNull(message = "recipientId is required")
        UUID recipientId,

        UUID actorId,

        @NotNull(message = "type is required")
        NotificationType type,

        @NotBlank(message = "title is required")
        @Size(max = 160, message = "title must be 160 characters or fewer")
        String title,

        @NotBlank(message = "message is required")
        @Size(max = 500, message = "message must be 500 characters or fewer")
        String message,

        UUID projectId,
        UUID taskId,

        @Size(max = 160, message = "dedupeKey must be 160 characters or fewer")
        String dedupeKey) {
}
