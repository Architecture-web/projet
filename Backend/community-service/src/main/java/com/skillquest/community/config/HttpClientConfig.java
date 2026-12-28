package com.skillquest.community.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Clients HTTP synchrones (REST) vers auth-service, gamification-service et mentorship-service.
 * Transmet l'en-tête interne {@code X-Internal-Key} attendu par auth-service.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    RestClient authServiceRestClient(
            CommunityProperties props,
            @Value("${community.security.internal-api-key:skillquest-dev-internal-key}") String internalApiKey) {
        return buildClient(props.authService(), internalApiKey);
    }

    @Bean
    RestClient gamificationServiceRestClient(CommunityProperties props) {
        return buildClient(props.gamificationService(), null);
    }

    @Bean
    RestClient mentorshipServiceRestClient(CommunityProperties props) {
        return buildClient(props.mentorshipService(), null);
    }

    private RestClient buildClient(CommunityProperties.ServiceEndpoint endpoint, String internalApiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(endpoint.connectTimeout());
        factory.setReadTimeout(endpoint.readTimeout());
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(endpoint.baseUrl())
                .requestFactory(factory);
        if (internalApiKey != null && !internalApiKey.isBlank()) {
            builder.defaultHeader("X-Internal-Key", internalApiKey);
        }
        return builder.build();
    }
}
