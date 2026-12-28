package com.skillquest.community.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés de configuration centralisées pour community-service.
 */
@ConfigurationProperties(prefix = "community")
public record CommunityProperties(
        ServiceEndpoint authService,
        ServiceEndpoint gamificationService,
        ServiceEndpoint mentorshipService,
        Cors cors,
        Security security,
        Messaging messaging) {

    public record ServiceEndpoint(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Security(String jwtSecret, boolean requireAuth, boolean requireAdminAuth) {
    }

    public record Messaging(
            String exchange,
            String deadLetterExchange,
            String deadLetterQueue,
            String abuseReportedRoutingKey,
            String commentUpvotedRoutingKey,
            String solutionAcceptedRoutingKey,
            String resourceSharedRoutingKey,
            String badgeUnlockedQueue,
            String badgeUnlockedRoutingKey,
            String mentorVerifiedQueue,
            String mentorVerifiedRoutingKey,
            String sessionCompletedQueue,
            String sessionCompletedRoutingKey) {
    }
}
