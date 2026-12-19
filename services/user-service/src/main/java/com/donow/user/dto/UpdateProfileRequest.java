package com.donow.user.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 1, max = 80) String displayName,
        @Size(max = 500)
        @Pattern(regexp = "^$|^https?://.+", message = "must be an absolute http(s) URL")
        String avatarUrl,
        @Size(max = 500) String bio,
        @Size(max = 64) String timezone) {
}
