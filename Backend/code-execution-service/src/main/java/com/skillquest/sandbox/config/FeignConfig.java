package com.skillquest.sandbox.config;

import feign.RequestInterceptor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class FeignConfig {

    /** course-service doit savoir QUI demande l'exercice (inscrit ? lecon ouverte ?) : on lui relaie le jeton recu. */
    @Bean
    RequestInterceptor bearerTokenRelay() {
        return template -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.getToken().getTokenValue());
            }
        };
    }
}
