package com.skillquest.notification.messaging;

import java.util.UUID;

/** Compte créé, publié par auth-service (clé auth.user.registered). */
public record UserRegisteredEvent(String eventId, UUID userId, String email, String fullName, String role) {
}
