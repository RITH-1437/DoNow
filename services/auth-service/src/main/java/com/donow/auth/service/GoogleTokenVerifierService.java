package com.donow.auth.service;

import com.donow.auth.exception.GoogleAuthenticationException;
import com.donow.auth.exception.GoogleSignInUnavailableException;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Verifies Google Identity Services ID tokens (signature via Google's public certs, {@code exp},
 * {@code iss} and {@code aud}) using the official {@link GoogleIdTokenVerifier}.
 *
 * <p>Only the public client ID is required. A blank {@code google.client-id} does not break startup;
 * verification calls fail with {@link GoogleSignInUnavailableException} ({@code 503}) instead.
 */
@Service
public class GoogleTokenVerifierService {

    private static final Logger log = LoggerFactory.getLogger(GoogleTokenVerifierService.class);
    private static final List<String> ISSUERS = List.of("accounts.google.com", "https://accounts.google.com");

    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifierService(@Value("${google.client-id:}") String googleClientId) {
        String clientId = googleClientId == null ? "" : googleClientId.trim();
        if (clientId.isEmpty()) {
            log.warn("GOOGLE_CLIENT_ID is not set: POST /api/auth/google will respond 503");
            this.verifier = null;
        } else {
            // The verifier caches Google's public certificates and refreshes them per Cache-Control.
            this.verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(Collections.singletonList(clientId))
                    .setIssuers(ISSUERS)
                    .build();
        }
    }

    public boolean isConfigured() {
        return verifier != null;
    }

    public GoogleUserInfo verify(String idToken) {
        if (verifier == null) {
            throw new GoogleSignInUnavailableException("Google Sign-In is not configured on the server");
        }

        GoogleIdToken token;
        try {
            token = verifier.verify(idToken);
        } catch (IOException ex) {
            log.warn("Unable to fetch Google public keys: {}", ex.getMessage());
            throw new GoogleSignInUnavailableException("Google Sign-In is temporarily unavailable. Please try again.");
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            // IllegalArgumentException: token is not a well-formed JWS.
            throw new GoogleAuthenticationException("Invalid Google ID token");
        }
        if (token == null) {
            // Bad signature, expired, wrong audience or wrong issuer.
            throw new GoogleAuthenticationException("Invalid or expired Google ID token");
        }

        GoogleIdToken.Payload payload = token.getPayload();
        if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new GoogleAuthenticationException("Google account email is not verified");
        }
        String sub = payload.getSubject();
        String email = payload.getEmail();
        if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
            throw new GoogleAuthenticationException("Google ID token is missing required claims");
        }

        return new GoogleUserInfo(
                sub,
                email.trim().toLowerCase(Locale.ROOT),
                asString(payload.get("name")),
                asString(payload.get("picture")));
    }

    private static String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}
