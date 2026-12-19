package com.donow.auth.service;

/**
 * Verified identity extracted from a Google ID token.
 *
 * @param sub     Google's immutable subject identifier
 * @param email   lower-cased, trimmed, verified email
 * @param name    display name (may be null)
 * @param picture avatar URL (may be null)
 */
public record GoogleUserInfo(String sub, String email, String name, String picture) {
}
