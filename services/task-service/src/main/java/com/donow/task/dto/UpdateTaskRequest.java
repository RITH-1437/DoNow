package com.donow.task.dto;

import com.donow.task.entity.TaskPriority;
import com.donow.task.entity.TaskStatus;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record UpdateTaskRequest(
        @Size(max = 200, message = "Title must be 200 characters or fewer")
        String title,

        @Size(max = 2000, message = "Description must be 2000 characters or fewer")
        String description,

        UUID projectId,
        Boolean clearProject,
        UUID assigneeId,
        TaskStatus status,
        TaskPriority priority,
        Instant dueDate) {
}
