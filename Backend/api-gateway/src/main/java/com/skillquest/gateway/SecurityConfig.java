package com.skillquest.gateway;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.util.matcher.PathPatternParserServerWebExchangeMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Premier contrôle des requêtes : jeton JWT valide pour tout ce qui n'est pas public. Les services gardent leurs propres
 * contrôles (rôles, propriétaire, jetons révoqués). La protection CSRF est inutile : l'identité vient de l'en-tête
 * Authorization, qu'un navigateur n'ajoute jamais tout seul.
 */
@Configuration
@EnableWebFluxSecurity
@SuppressWarnings("java:S4502")
public class SecurityConfig {

    /**
     * Connexion, renouvellement et déconnexion : le jeton n'est pas vérifié ici, car il peut être expiré (une
     * déconnexion doit toujours révoquer la session). auth-service protège lui-même ses routes privées.
     */
    @Bean
    @Order(1)
    SecurityWebFilterChain authRoutes(ServerHttpSecurity http) {
        return http.securityMatcher(new PathPatternParserServerWebExchangeMatcher("/api/auth/**"))
                .cors(Customizer.withDefaults())
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchange -> exchange.anyExchange().permitAll())
                .build();
    }

    @Bean
    @Order(2)
    SecurityWebFilterChain otherRoutes(ServerHttpSecurity http) {
        return http.cors(Customizer.withDefaults())
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchange -> exchange
                        // Appels entre services uniquement : ils ne passent pas par la gateway
                        .pathMatchers("/api/notifications/direct-email").denyAll()
                        .pathMatchers(HttpMethod.POST, "/api/gamification/profiles").denyAll()
                        // Pages web, état des services et consultation publique
                        .pathMatchers(HttpMethod.GET, "/", "/*.html", "/*.js", "/*.css", "/favicon.ico", "/actuator/health",
                                "/api/services", "/api/jobs", "/api/jobs/*", "/api/courses/**", "/api/gamification/**",
                                "/api/certifications/**", "/api/community/threads/**", "/api/community/groups/**",
                                "/api/community/users/**", "/api/mentorship/mentors/**", "/api/mentorship/slots/**").permitAll()
                        // Le navigateur ne peut pas envoyer d'en-tête : notification-service vérifie le jeton de l'URL
                        .pathMatchers("/ws/notifications").permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
                .build();
    }

    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${gateway.jwt-secret}") String secret) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
        return NimbusReactiveJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${gateway.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Quiz-Session"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
