package com.skillquest.jobboard.domain;

/** Type de contrat proposé : emploi (CDI, CDD, freelance) ou parcours étudiant (stage, PFE, alternance). */
public enum ContractType {
    CDI,
    CDD,
    INTERNSHIP,
    /** Projet de fin d'études. */
    PFE,
    APPRENTICESHIP,
    FREELANCE
}
