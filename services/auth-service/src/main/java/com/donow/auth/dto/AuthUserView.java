package com.donow.auth.dto;

import com.donow.auth.entity.UserCredential;

import java.util.UUID;

public record AuthUserView(UUID id, String email, String displayName, String role) {

    public static AuthUserView from(UserCredential user) {
        return new AuthUserView(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name());
    }
}
