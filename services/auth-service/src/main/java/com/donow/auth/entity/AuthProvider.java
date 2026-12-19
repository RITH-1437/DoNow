package com.donow.auth.entity;

/**
 * How an account was originally created. Linked accounts keep {@link #LOCAL} because they still own a password.
 */
public enum AuthProvider {
    LOCAL,
    GOOGLE
}
