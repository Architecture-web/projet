package com.skillquest.auth.dto;

import com.skillquest.auth.model.AccountStatus;
import com.skillquest.auth.model.AuthProvider;
import com.skillquest.auth.model.User;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Compte vu par l'administrateur. provider : mode d'inscription (LOCAL = e-mail et mot de passe). */
public record AdminUserResponse(UUID id, String fullName, String email, AuthProvider provider, List<String> roles,
                                AccountStatus status, String blockedReason, Instant blockedAt, int reportCount,
                                Instant createdAt) {

    public static AdminUserResponse of(User user) {
        return new AdminUserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getProvider(),
            user.getRoles().stream().map(role -> role.getCode().name()).sorted().toList(), AccountStatus.of(user),
            user.getBlockedReason(), user.getBlockedAt(), user.getReportCount(), user.getCreatedAt());
    }
}
