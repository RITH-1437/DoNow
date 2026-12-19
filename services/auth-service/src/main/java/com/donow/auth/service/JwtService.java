package com.donow.auth.service;

import com.donow.auth.config.JwtProperties;
import com.donow.auth.entity.UserCredential;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Issues and parses HS256 access tokens. The secret is interpreted as raw UTF-8 bytes (never Base64)
 * and must be at least 32 bytes long.
 */
@Service
public class JwtService {

    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TYPE = "typ";
    private static final String TOKEN_TYPE_ACCESS = "access";

    private final SecretKey signingKey;
    private final JwtProperties properties;

    public JwtService(JwtProperties properties) {
        byte[] secretBytes = properties.secret() == null
                ? new byte[0]
                : properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes when encoded as UTF-8 for HS256");
        }
        if (properties.expirationMs() <= 0 || properties.refreshExpirationMs() <= 0) {
            throw new IllegalStateException("JWT expiration values must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.properties = properties;
    }

    public String generateAccessToken(UserCredential user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getId().toString())
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_TYPE, TOKEN_TYPE_ACCESS)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(properties.expirationMs())))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public Claims parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (!TOKEN_TYPE_ACCESS.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new JwtException("Not an access token");
        }
        if (claims.getSubject() == null
                || claims.get(CLAIM_EMAIL, String.class) == null
                || claims.get(CLAIM_ROLE, String.class) == null) {
            throw new JwtException("Access token is missing required claims");
        }
        return claims;
    }

    public long accessTokenTtlSeconds() {
        return properties.expirationMs() / 1000;
    }

    public long refreshTokenTtlSeconds() {
        return properties.refreshExpirationMs() / 1000;
    }
}
