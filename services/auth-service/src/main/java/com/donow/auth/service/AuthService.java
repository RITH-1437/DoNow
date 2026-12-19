package com.donow.auth.service;

import com.donow.auth.dto.AuthAccountView;
import com.donow.auth.dto.AuthResponse;
import com.donow.auth.dto.AuthUserView;
import com.donow.auth.dto.ChangePasswordRequest;
import com.donow.auth.dto.LoginRequest;
import com.donow.auth.dto.RegisterRequest;
import com.donow.auth.dto.TokenPair;
import com.donow.auth.entity.RefreshToken;
import com.donow.auth.entity.UserCredential;
import com.donow.auth.exception.AccountDisabledException;
import com.donow.auth.exception.BadRequestException;
import com.donow.auth.exception.EmailAlreadyRegisteredException;
import com.donow.auth.exception.GoogleAuthenticationException;
import com.donow.auth.exception.InvalidCredentialsException;
import com.donow.auth.exception.InvalidCurrentPasswordException;
import com.donow.auth.exception.InvalidRefreshTokenException;
import com.donow.auth.exception.ResourceNotFoundException;
import com.donow.auth.repository.UserCredentialRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    static final String GOOGLE_ONLY_LOGIN_MESSAGE =
            "This account uses Google Sign-In. Please continue with Google.";
    static final String GOOGLE_ONLY_PASSWORD_MESSAGE =
            "Google-only accounts do not have a local password.";
    private static final int DISPLAY_NAME_MAX = 80;
    private static final int AVATAR_URL_MAX = 500;

    private final UserCredentialRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final UserProfileClient userProfileClient;
    private final GoogleTokenVerifierService googleTokenVerifier;
    private final String dummyPasswordHash;

    public AuthService(UserCredentialRepository userRepository,
                       RefreshTokenService refreshTokenService,
                       JwtService jwtService,
                       PasswordEncoder passwordEncoder,
                       UserProfileClient userProfileClient,
                       GoogleTokenVerifierService googleTokenVerifier) {
        this.userRepository = userRepository;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.userProfileClient = userProfileClient;
        this.googleTokenVerifier = googleTokenVerifier;
        this.dummyPasswordHash = passwordEncoder.encode("donow-dummy-password");
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (request.password().equalsIgnoreCase(email)) {
            throw new BadRequestException("Password must not be equal to the email");
        }
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        UserCredential user = new UserCredential(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim());
        userRepository.save(user);

        // Best-effort: user-service may not be running yet, registration must still succeed.
        userProfileClient.createProfile(user.getId(), user.getEmail(), user.getDisplayName());

        IssuedRefreshToken refreshToken = refreshTokenService.issue(user.getId());
        String accessToken = jwtService.generateAccessToken(user);
        return AuthResponse.bearer(accessToken, refreshToken.rawToken(),
                jwtService.accessTokenTtlSeconds(), jwtService.refreshTokenTtlSeconds(),
                AuthUserView.from(user));
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserCredential user = userRepository.findByEmail(email).orElse(null);

        boolean hasLocalPassword = user != null && user.hasLocalPassword();
        // Always run BCrypt so response timing does not reveal whether the account exists.
        String hashToCheck = hasLocalPassword ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToCheck);
        if (user != null && !hasLocalPassword && user.isEnabled()) {
            throw new InvalidCredentialsException(GOOGLE_ONLY_LOGIN_MESSAGE);
        }
        if (user == null || !hasLocalPassword || !passwordMatches || !user.isEnabled()) {
            throw new InvalidCredentialsException();
        }

        return issueSession(user);
    }

    /**
     * Google Identity Services sign-in: verifies the Google ID token, then finds the account by Google
     * {@code sub}, links an existing account by verified email, or creates a Google-only account.
     */
    @Transactional
    public AuthResponse loginWithGoogle(String idToken) {
        GoogleUserInfo google = googleTokenVerifier.verify(idToken);

        UserCredential user = userRepository.findByGoogleSub(google.sub()).orElse(null);
        boolean created = false;
        if (user == null) {
            user = userRepository.findByEmail(google.email()).orElse(null);
            if (user != null) {
                if (!user.isEnabled()) {
                    throw new AccountDisabledException();
                }
                if (user.getGoogleSub() != null && !user.getGoogleSub().equals(google.sub())) {
                    throw new GoogleAuthenticationException(
                            "This email is already linked to a different Google account");
                }
                // Link: keep the existing UUID, role, projects and tasks.
                user.setGoogleSub(google.sub());
            } else {
                user = UserCredential.newGoogleUser(UUID.randomUUID(), google.email(),
                        googleDisplayName(google), google.sub());
                created = true;
            }
        }
        if (!user.isEnabled()) {
            throw new AccountDisabledException();
        }

        AuthResponse response = issueSession(user);
        if (created) {
            // Best-effort: user-service may not be running yet, sign-in must still succeed.
            userProfileClient.createProfile(user.getId(), user.getEmail(), user.getDisplayName(),
                    safeAvatarUrl(google.picture()));
        }
        return response;
    }

    private AuthResponse issueSession(UserCredential user) {
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        IssuedRefreshToken refreshToken = refreshTokenService.issue(user.getId());
        String accessToken = jwtService.generateAccessToken(user);
        return AuthResponse.bearer(accessToken, refreshToken.rawToken(),
                jwtService.accessTokenTtlSeconds(), jwtService.refreshTokenTtlSeconds(),
                AuthUserView.from(user));
    }

    private static String googleDisplayName(GoogleUserInfo google) {
        String name = google.name();
        if (name == null || name.isBlank()) {
            name = google.email().substring(0, Math.max(google.email().indexOf('@'), 1));
        }
        name = name.trim();
        return name.length() > DISPLAY_NAME_MAX ? name.substring(0, DISPLAY_NAME_MAX) : name;
    }

    private static String safeAvatarUrl(String picture) {
        if (picture == null || picture.length() > AVATAR_URL_MAX || !picture.startsWith("https://")) {
            return null;
        }
        return picture;
    }

    @Transactional
    public TokenPair refresh(String rawRefreshToken) {
        RefreshToken stored = refreshTokenService.findByRawToken(rawRefreshToken)
                .orElseThrow(InvalidRefreshTokenException::new);

        if (stored.isRevoked()) {
            // Reuse of a rotated/revoked token: revoke the whole family.
            refreshTokenService.revokeAll(stored.getUserId());
            throw new InvalidRefreshTokenException();
        }
        if (!stored.getExpiresAt().isAfter(Instant.now())) {
            refreshTokenService.revoke(stored);
            throw new InvalidRefreshTokenException();
        }

        UserCredential user = userRepository.findById(stored.getUserId())
                .orElseThrow(InvalidRefreshTokenException::new);

        refreshTokenService.revoke(stored);
        IssuedRefreshToken rotated = refreshTokenService.issue(user.getId());
        String accessToken = jwtService.generateAccessToken(user);

        return TokenPair.bearer(accessToken, rotated.rawToken(),
                jwtService.accessTokenTtlSeconds(), jwtService.refreshTokenTtlSeconds());
    }

    @Transactional
    public void logout(UUID userId, String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            refreshTokenService.revokeAll(userId);
            return;
        }
        refreshTokenService.findByRawToken(rawRefreshToken)
                .filter(token -> token.getUserId().equals(userId))
                .ifPresent(refreshTokenService::revoke);
    }

    @Transactional(readOnly = true)
    public AuthAccountView me(UUID userId) {
        UserCredential user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return AuthAccountView.from(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        UserCredential user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!user.hasLocalPassword()) {
            throw new BadRequestException(GOOGLE_ONLY_PASSWORD_MESSAGE);
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new BadRequestException("New password must be different from the current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenService.revokeAll(userId);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
