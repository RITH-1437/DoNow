package com.donow.auth.service;

import com.donow.auth.config.JwtProperties;
import com.donow.auth.entity.UserCredential;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-more-than-32-bytes";
    private static final JwtProperties PROPERTIES = new JwtProperties(SECRET, 86_400_000L, 604_800_000L);
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    private final JwtService jwtService = new JwtService(PROPERTIES);

    @Test
    void generatesAccessTokenWithContractClaims() {
        UserCredential user = new UserCredential(UUID.randomUUID(), "ada@example.com",
                "irrelevant-hash", "Ada Lovelace");

        String token = jwtService.generateAccessToken(user);
        Claims claims = jwtService.parseAccessToken(token);

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.get("email", String.class)).isEqualTo("ada@example.com");
        assertThat(claims.get("role", String.class)).isEqualTo("USER");
        assertThat(claims.get("typ", String.class)).isEqualTo("access");
        assertThat(claims.getExpiration()).isAfter(new Date());
        assertThat(jwtService.accessTokenTtlSeconds()).isEqualTo(86_400L);
        assertThat(jwtService.refreshTokenTtlSeconds()).isEqualTo(604_800L);
    }

    @Test
    void rejectsSecretsShorterThan32Utf8Bytes() {
        JwtProperties shortSecret = new JwtProperties("too-short", 86_400_000L, 604_800_000L);

        assertThatThrownBy(() -> new JwtService(shortSecret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void rejectsTokensThatAreNotAccessTokens() {
        Instant now = Instant.now();
        String refreshLikeToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "ada@example.com")
                .claim("role", "USER")
                .claim("typ", "refresh")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(KEY, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> jwtService.parseAccessToken(refreshLikeToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void refreshTokenHashIsStableSha256Hex() {
        String first = RefreshTokenService.sha256Hex("raw-refresh-token");
        String second = RefreshTokenService.sha256Hex("raw-refresh-token");

        assertThat(first).isEqualTo(second).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(RefreshTokenService.sha256Hex("another-token")).isNotEqualTo(first);
    }
}
