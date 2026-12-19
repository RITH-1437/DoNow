package com.donow.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT settings bound from {@code app.jwt.*} (fed by JWT_SECRET, JWT_EXPIRATION_MS,
 * JWT_REFRESH_EXPIRATION_MS).
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, long expirationMs, long refreshExpirationMs) {
}
