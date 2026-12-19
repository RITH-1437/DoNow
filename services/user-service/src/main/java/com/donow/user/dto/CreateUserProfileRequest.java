package com.donow.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateUserProfileRequest(
        @NotNull UUID userId,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 80) String displayName,
        String role,
        @Size(max = 500) String avatarUrl) {
}
