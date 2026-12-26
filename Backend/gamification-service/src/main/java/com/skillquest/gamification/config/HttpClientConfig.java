package com.skillquest.gamification.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    @Bean
    RestClient authServiceRestClient(GamificationProperties props,
                                     @Value("${INTERNAL_API_KEY:skillquest-dev-internal-key}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.courseService().connectTimeout());
        factory.setReadTimeout(props.courseService().readTimeout());
        return RestClient.builder()
                .baseUrl(props.authService().baseUrl())
                .defaultHeader("X-Internal-Key", internalKey)
                .requestFactory(factory)
                .build();
    }

    @Bean
    RestClient courseServiceRestClient(GamificationProperties props) {
        GamificationProperties.CourseService cfg = props.courseService();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(cfg.connectTimeout());
        factory.setReadTimeout(cfg.readTimeout());
        return RestClient.builder()
                .baseUrl(cfg.baseUrl())
                .requestFactory(factory)
                .build();
    }
}
