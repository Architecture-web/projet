package com.skillquest.jobboard.domain;

public enum ApplicationStatus {
    UNDER_REVIEW,
    INTERVIEW,
    ACCEPTED,
    REJECTED,
    /** Candidature retirée par le candidat lui-même. */
    WITHDRAWN
}
