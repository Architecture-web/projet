package com.skillquest.mentorship.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Clients HTTP synchrones (REST) vers community-service et auth-service (avec X-Internal-Key).
 */
@Configuration
public class HttpClientConfig {

    @Bean
    RestClient communityServiceRestClient(MentorshipProperties props) {
        return buildClient(props.communityService(), null);
    }

    @Bean
    RestClient authServiceRestClient(
            MentorshipProperties props,
            @Value("${mentorship.security.internal-api-key:skillquest-dev-internal-key}") String internalApiKey) {
        return buildClient(props.authService(), internalApiKey);
    }

    private RestClient buildClient(MentorshipProperties.ServiceEndpoint endpoint, String internalApiKey) {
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
