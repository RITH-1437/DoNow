package com.donow.auth.exception;

/** Invalid/expired/foreign Google ID token or unverified Google email. Mapped to {@code 401}. */
public class GoogleAuthenticationException extends RuntimeException {

    public GoogleAuthenticationException(String message) {
        super(message);
    }
}
