package com.skillquest.course.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    @Bean
    RestClient authServiceRestClient(@Value("${course.auth-service.base-url}") String baseUrl,
                                     @Value("${course.auth-service.connect-timeout}") Duration connectTimeout,
                                     @Value("${course.auth-service.read-timeout}") Duration readTimeout,
                                     @Value("${course.auth-service.internal-key}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(baseUrl).defaultHeader("X-Internal-Key", internalKey)
                .requestFactory(factory).build();
    }
}
