package com.donow.auth.service;

import com.donow.auth.config.JwtProperties;
import com.donow.auth.dto.AuthResponse;
import com.donow.auth.dto.ChangePasswordRequest;
import com.donow.auth.dto.LoginRequest;
import com.donow.auth.entity.AuthProvider;
import com.donow.auth.entity.Role;
import com.donow.auth.entity.UserCredential;
import com.donow.auth.exception.AccountDisabledException;
import com.donow.auth.exception.BadRequestException;
import com.donow.auth.exception.GoogleAuthenticationException;
import com.donow.auth.exception.GoogleSignInUnavailableException;
import com.donow.auth.exception.InvalidCredentialsException;
import com.donow.auth.repository.UserCredentialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceGoogleLoginTest {

    private static final String ID_TOKEN = "google-id-token";
    private static final GoogleUserInfo GOOGLE_ADA = new GoogleUserInfo(
            "google-sub-123", "ada@example.com", "Ada Lovelace", "https://lh3.googleusercontent.com/a/ada");

    private final UserCredentialRepository userRepository = mock(UserCredentialRepository.class);
    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final UserProfileClient userProfileClient = mock(UserProfileClient.class);
    private final GoogleTokenVerifierService googleVerifier = mock(GoogleTokenVerifierService.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final JwtService jwtService = new JwtService(
            new JwtProperties("unit-test-secret-key-with-more-than-32-bytes", 86_400_000L, 604_800_000L));

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, refreshTokenService, jwtService, passwordEncoder,
                userProfileClient, googleVerifier);
        when(refreshTokenService.issue(any())).thenReturn(new IssuedRefreshToken("raw-refresh", null));
        when(userRepository.save(any(UserCredential.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsNewGoogleUserWhenNoAccountExists() {
        when(googleVerifier.verify(ID_TOKEN)).thenReturn(GOOGLE_ADA);
        when(userRepository.findByGoogleSub("google-sub-123")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.empty());

        AuthResponse response = authService.loginWithGoogle(ID_TOKEN);

        ArgumentCaptor<UserCredential> saved = ArgumentCaptor.forClass(UserCredential.class);
        verify(userRepository).save(saved.capture());
        UserCredential user = saved.getValue();
        assertThat(user.getEmail()).isEqualTo("ada@example.com");
        assertThat(user.getPasswordHash()).isNull();
        assertThat(user.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getGoogleSub()).isEqualTo("google-sub-123");
        assertThat(user.getRole()).isEqualTo(Role.USER);
        assertThat(user.isEnabled()).isTrue();

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isEqualTo("raw-refresh");
        assertThat(response.user().email()).isEqualTo("ada@example.com");
        assertThat(response.user().displayName()).isEqualTo("Ada Lovelace");
        assertThat(jwtService.parseAccessToken(response.accessToken()).getSubject())
                .isEqualTo(user.getId().toString());
        verify(userProfileClient).createProfile(user.getId(), "ada@example.com", "Ada Lovelace",
                "https://lh3.googleusercontent.com/a/ada");
    }

    @Test
    void fallsBackToEmailPrefixWhenGoogleNameMissing() {
        when(googleVerifier.verify(ID_TOKEN))
                .thenReturn(new GoogleUserInfo("sub-x", "grace.hopper@example.com", null, null));
        when(userRepository.findByGoogleSub("sub-x")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("grace.hopper@example.com")).thenReturn(Optional.empty());

        AuthResponse response = authService.loginWithGoogle(ID_TOKEN);

        assertThat(response.user().displayName()).isEqualTo("grace.hopper");
    }

    @Test
    void linksGoogleToExistingEmailAccountKeepingIdentity() {
        UUID existingId = UUID.randomUUID();
        UserCredential existing = new UserCredential(existingId, "ada@example.com",
                passwordEncoder.encode("Sup3rSecret!"), "Ada L.");
        when(googleVerifier.verify(ID_TOKEN)).thenReturn(GOOGLE_ADA);
        when(userRepository.findByGoogleSub("google-sub-123")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(existing));

        AuthResponse response = authService.loginWithGoogle(ID_TOKEN);

        assertThat(existing.getGoogleSub()).isEqualTo("google-sub-123");
        assertThat(existing.getId()).isEqualTo(existingId);
        assertThat(existing.getRole()).isEqualTo(Role.USER);
        assertThat(existing.hasLocalPassword()).isTrue();
        assertThat(existing.getAuthProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(response.user().id()).isEqualTo(existingId);
        assertThat(response.user().role()).isEqualTo("USER");
        verify(userProfileClient, never()).createProfile(any(), anyString(), anyString(), any());
    }

    @Test
    void signsInReturningGoogleUserBySub() {
        UserCredential linked = UserCredential.newGoogleUser(UUID.randomUUID(), "ada@example.com",
                "Ada", "google-sub-123");
        when(googleVerifier.verify(ID_TOKEN)).thenReturn(GOOGLE_ADA);
        when(userRepository.findByGoogleSub("google-sub-123")).thenReturn(Optional.of(linked));

        AuthResponse response = authService.loginWithGoogle(ID_TOKEN);

        assertThat(response.user().id()).isEqualTo(linked.getId());
        verify(userRepository, never()).findByEmail(anyString());
    }

    @Test
    void rejectsInvalidGoogleToken() {
        when(googleVerifier.verify(ID_TOKEN))
                .thenThrow(new GoogleAuthenticationException("Invalid or expired Google ID token"));

        assertThatThrownBy(() -> authService.loginWithGoogle(ID_TOKEN))
                .isInstanceOf(GoogleAuthenticationException.class)
                .hasMessageContaining("Invalid or expired");
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void rejectsUnverifiedGoogleEmail() {
        when(googleVerifier.verify(ID_TOKEN))
                .thenThrow(new GoogleAuthenticationException("Google account email is not verified"));

        assertThatThrownBy(() -> authService.loginWithGoogle(ID_TOKEN))
                .isInstanceOf(GoogleAuthenticationException.class)
                .hasMessageContaining("not verified");
        verify(userRepository, never()).save(any());
    }

    @Test
    void realVerifierRejectsWhenClientIdBlank() {
        GoogleTokenVerifierService unconfigured = new GoogleTokenVerifierService("  ");

        assertThat(unconfigured.isConfigured()).isFalse();
        assertThatThrownBy(() -> unconfigured.verify(ID_TOKEN))
                .isInstanceOf(GoogleSignInUnavailableException.class);
    }

    @Test
    void realVerifierRejectsMalformedToken() {
        GoogleTokenVerifierService verifier = new GoogleTokenVerifierService("client-id.apps.googleusercontent.com");

        assertThatThrownBy(() -> verifier.verify("not-a-jwt"))
                .isInstanceOf(GoogleAuthenticationException.class);
    }

    @Test
    void rejectsDisabledAccount() {
        UserCredential disabled = UserCredential.newGoogleUser(UUID.randomUUID(), "ada@example.com",
                "Ada", "google-sub-123");
        disabled.setEnabled(false);
        when(googleVerifier.verify(ID_TOKEN)).thenReturn(GOOGLE_ADA);
        when(userRepository.findByGoogleSub("google-sub-123")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> authService.loginWithGoogle(ID_TOKEN))
                .isInstanceOf(AccountDisabledException.class);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void passwordLoginOnGoogleOnlyAccountIsRejectedCleanly() {
        UserCredential googleOnly = UserCredential.newGoogleUser(UUID.randomUUID(), "ada@example.com",
                "Ada", "google-sub-123");
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(googleOnly));

        assertThatThrownBy(() -> authService.login(new LoginRequest("Ada@Example.com", "whatever123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage(AuthService.GOOGLE_ONLY_LOGIN_MESSAGE);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void changePasswordOnGoogleOnlyAccountIsBadRequest() {
        UserCredential googleOnly = UserCredential.newGoogleUser(UUID.randomUUID(), "ada@example.com",
                "Ada", "google-sub-123");
        when(userRepository.findById(eq(googleOnly.getId()))).thenReturn(Optional.of(googleOnly));

        assertThatThrownBy(() -> authService.changePassword(googleOnly.getId(),
                new ChangePasswordRequest("anything123", "NewPassword123")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(AuthService.GOOGLE_ONLY_PASSWORD_MESSAGE);
    }
}
