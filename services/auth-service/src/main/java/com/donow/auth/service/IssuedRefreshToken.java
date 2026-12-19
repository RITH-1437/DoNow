package com.donow.auth.service;

import com.donow.auth.entity.RefreshToken;

public record IssuedRefreshToken(String rawToken, RefreshToken entity) {
}
