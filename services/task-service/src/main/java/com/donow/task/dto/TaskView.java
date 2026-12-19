package com.donow.task.dto;

import com.donow.task.entity.Task;
import com.donow.task.entity.TaskPriority;
import com.donow.task.entity.TaskStatus;

import java.time.Instant;
import java.util.UUID;

public record TaskView(
        UUID id,
        UUID ownerId,
        UUID projectId,
        UUID assigneeId,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        Instant dueDate,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static TaskView from(Task task) {
        return new TaskView(
                task.getId(),
                task.getOwnerId(),
                task.getProjectId(),
                task.getAssigneeId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getDueDate(),
                task.getCompletedAt(),
                task.getCreatedAt(),
                task.getUpdatedAt());
    }
}
