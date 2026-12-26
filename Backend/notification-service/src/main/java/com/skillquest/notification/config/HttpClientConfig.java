package com.skillquest.notification.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    /** Client REST vers auth-service, pour retrouver l'e-mail d'un utilisateur. Délais courts : ne bloque pas la file. */
    @Bean
    RestClient authServiceRestClient(@Value("${notification.auth-service.base-url}") String baseUrl,
                                     @Value("${INTERNAL_API_KEY:skillquest-dev-internal-key}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(2000);
        return RestClient.builder().baseUrl(baseUrl)
                .defaultHeader("X-Internal-Key", internalKey).requestFactory(factory).build();
    }
}
