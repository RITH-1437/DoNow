package com.donow.user.dto;

import com.donow.user.entity.UserProfile;

import java.util.UUID;

public record UserSummaryView(UUID id, String displayName, String avatarUrl, String bio) {

    public static UserSummaryView from(UserProfile profile) {
        return new UserSummaryView(profile.getId(), profile.getDisplayName(),
                profile.getAvatarUrl(), profile.getBio());
    }
}
