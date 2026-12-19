package com.donow.auth.service;

import com.donow.auth.config.JwtProperties;
import com.donow.auth.entity.RefreshToken;
import com.donow.auth.repository.RefreshTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;

    public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional
    public IssuedRefreshToken issue(UUID userId) {
        byte[] rawBytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(rawBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);

        RefreshToken token = new RefreshToken(
                UUID.randomUUID(),
                userId,
                sha256Hex(rawToken),
                Instant.now().plusMillis(properties.refreshExpirationMs()));
        repository.save(token);
        return new IssuedRefreshToken(rawToken, token);
    }

    @Transactional(readOnly = true)
    public Optional<RefreshToken> findByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        return repository.findByTokenHash(sha256Hex(rawToken));
    }

    @Transactional
    public void revoke(RefreshToken token) {
        if (!token.isRevoked()) {
            token.setRevoked(true);
            repository.save(token);
        }
    }

    @Transactional
    public void revokeAll(UUID userId) {
        repository.revokeAllByUserId(userId);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
