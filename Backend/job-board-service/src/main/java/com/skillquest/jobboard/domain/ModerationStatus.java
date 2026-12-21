package com.skillquest.jobboard.domain;

/** Décision de l'administrateur sur une offre proposée par un recruteur. */
public enum ModerationStatus {
    /** Envoyée par le recruteur, en attente de décision : invisible pour les étudiants. */
    PENDING,
    /** Acceptée : publiée. */
    APPROVED,
    /** Refusée : jamais publiée. */
    REJECTED
}
