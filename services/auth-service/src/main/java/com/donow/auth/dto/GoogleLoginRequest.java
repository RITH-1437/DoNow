package com.donow.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/auth/google}: the Google Identity Services credential (ID token JWT). */
public record GoogleLoginRequest(@NotBlank @Size(max = 8192) String idToken) {
}
