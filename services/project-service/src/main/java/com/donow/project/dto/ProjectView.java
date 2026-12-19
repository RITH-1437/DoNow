package com.donow.project.dto;

import com.donow.project.entity.Project;

import java.time.Instant;
import java.util.UUID;

public record ProjectView(
        UUID id,
        UUID ownerId,
        String name,
        String description,
        String color,
        Instant createdAt,
        Instant updatedAt) {

    public static ProjectView from(Project project) {
        return new ProjectView(
                project.getId(),
                project.getOwnerId(),
                project.getName(),
                project.getDescription(),
                project.getColor(),
                project.getCreatedAt(),
                project.getUpdatedAt());
    }
}
