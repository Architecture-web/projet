package com.skillquest.auth.dto;

import jakarta.validation.constraints.Size;

/** Motif facultatif, montré à l'utilisateur quand il essaie de se connecter. */
public record BlockUserRequest(@Size(max = 255, message = "Le motif ne peut pas dépasser 255 caractères") String reason) {
}
