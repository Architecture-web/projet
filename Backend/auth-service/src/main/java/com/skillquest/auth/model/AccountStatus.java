package com.skillquest.auth.model;

public enum AccountStatus {
    ACTIVE,
    /** E-mail pas encore vérifié. */
    PENDING,
    BLOCKED;

    public static AccountStatus of(User user) {
        if (user.isBlocked()) {
            return BLOCKED;
        }
        return Boolean.TRUE.equals(user.getEmailVerified()) ? ACTIVE : PENDING;
    }
}
