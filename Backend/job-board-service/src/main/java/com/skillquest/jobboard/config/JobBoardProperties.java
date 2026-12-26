package com.skillquest.jobboard.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Paramètres du service, liés au préfixe {@code jobboard} de application.yml. */
@ConfigurationProperties(prefix = "jobboard")
public record JobBoardProperties(Gamification gamification, Security security, Cors cors,
                                 Messaging messaging, Search search, Auth auth, Notifications notifications) {

    public record Gamification(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    /** auth-service : sert à retrouver le nom et l'e-mail d'un étudiant à notifier. */
    public record Auth(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Security(String jwtSecret) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Messaging(String exchange, String jobApplicationSubmittedRoutingKey,
                            String jobApplicationStatusChangedRoutingKey, String jobMatchFoundRoutingKey,
                            String badgeUnlockedQueue, String badgeUnlockedRoutingKey) {
    }

    public record Search(int maxPageSize, int matchingCandidatePool) {
    }

    /**
     * Notification des étudiants éligibles à la publication d'une offre : activée ou non, nombre maximum
     * d'étudiants notifiés par offre, et nombre d'étudiants examinés dans le classement de gamification.
     */
    public record Notifications(boolean enabled, int maxRecipients, int leaderboardSize) {
    }
}
