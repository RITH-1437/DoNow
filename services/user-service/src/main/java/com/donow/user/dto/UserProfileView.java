package com.donow.user.dto;

import com.donow.user.entity.UserProfile;

import java.time.Instant;
import java.util.UUID;

public record UserProfileView(
        UUID id,
        String email,
        String displayName,
        String avatarUrl,
        String bio,
        String timezone,
        String role,
        Instant createdAt,
        Instant updatedAt) {

    public static UserProfileView from(UserProfile profile, String role) {
        return new UserProfileView(profile.getId(), profile.getEmail(), profile.getDisplayName(),
                profile.getAvatarUrl(), profile.getBio(), profile.getTimezone(), role,
                profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
