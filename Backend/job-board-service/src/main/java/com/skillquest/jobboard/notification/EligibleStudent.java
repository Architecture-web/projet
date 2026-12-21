package com.skillquest.jobboard.notification;

/** Un étudiant qui remplit les règles de recrutement d'une offre, avec de quoi le notifier. */
public record EligibleStudent(String userId, String email, String fullName, int matchingScore, int matchedSkills) {
}
