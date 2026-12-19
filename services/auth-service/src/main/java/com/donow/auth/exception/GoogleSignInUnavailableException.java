package com.donow.auth.exception;

/** Google Sign-In is not configured ({@code GOOGLE_CLIENT_ID} blank) or Google certs are unreachable. Mapped to {@code 503}. */
public class GoogleSignInUnavailableException extends RuntimeException {

    public GoogleSignInUnavailableException(String message) {
        super(message);
    }
}
