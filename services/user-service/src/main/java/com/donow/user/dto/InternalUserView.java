package com.donow.user.dto;

import com.donow.user.entity.UserProfile;

import java.util.UUID;

public record InternalUserView(UUID id, String email, String displayName, String role) {

    public static InternalUserView from(UserProfile profile) {
        return new InternalUserView(profile.getId(), profile.getEmail(), profile.getDisplayName(), "USER");
    }
}
