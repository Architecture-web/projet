package com.skillquest.mentorship.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mentorship")
public record MentorshipProperties(
        ServiceEndpoint communityService,
        ServiceEndpoint authService,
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
            String mentorVerifiedRoutingKey,
            String sessionBookedRoutingKey,
            String sessionCompletedRoutingKey,
            String commentUpvotedQueue,
            String commentUpvotedRoutingKey,
            String solutionAcceptedQueue,
            String solutionAcceptedRoutingKey,
            String abuseReportedQueue,
            String abuseReportedRoutingKey) {
    }
}
