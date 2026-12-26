package com.skillquest.auth.event;

import java.util.UUID;

/** Événement interne : compte créé, à synchroniser avec les autres services une fois la transaction validée. */
public record UserCreated(UUID userId) {
}
