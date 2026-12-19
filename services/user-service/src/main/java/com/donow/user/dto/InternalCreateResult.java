package com.donow.user.dto;

import com.donow.user.entity.UserProfile;

public record InternalCreateResult(UserProfileView profile, boolean created) {

    public static InternalCreateResult of(UserProfile profile, String role, boolean created) {
        return new InternalCreateResult(UserProfileView.from(profile, role), created);
    }
}
