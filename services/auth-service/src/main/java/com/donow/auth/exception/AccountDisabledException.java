package com.donow.auth.exception;

/** The account exists but is disabled. Mapped to {@code 403}. */
public class AccountDisabledException extends RuntimeException {

    public AccountDisabledException() {
        super("This account is disabled");
    }
}
