package com.donow.project.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddProjectMemberRequest(
        @NotNull(message = "userId is required")
        UUID userId) {
}
