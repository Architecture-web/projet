package com.skillquest.jobboard.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Sécurité : les JWT sont émis par auth-service (HS512, secret partagé). L'identité du candidat
 * ou du recruteur est le champ {@code sub}, ses rôles sont dans le champ {@code roles}.
 * <ul>
 *   <li>consultation des offres ({@code GET /api/jobs}, {@code GET /api/jobs/{id}}) : publique ;</li>
 *   <li>{@code GET /api/jobs/matched} : tout utilisateur connecté ;</li>
 *   <li>{@code POST /api/jobs} et {@code GET /api/jobs/mine} : ROLE_RECRUITER ou ROLE_ADMIN ;</li>
 *   <li>{@code POST /api/jobs/{id}/apply} et {@code GET /api/jobs/{id}/skill-gap} : ROLE_STUDENT ;</li>
 *   <li>{@code GET /api/jobs/{id}/applications} et {@code PATCH /api/jobs/{id}/applications/{applicationId}/status}
 *       (voir les candidats d'une offre, les convoquer, accepter ou refuser) : ROLE_ADMIN, ou ROLE_RECRUITER
 *       pour ses propres offres uniquement ;</li>
 *   <li>{@code GET /api/jobs/{id}/talents} (vivier de talents) et {@code POST /api/jobs/{id}/talents/{candidateId}/invite}
 *       (inviter un étudiant à postuler) : même règle, ROLE_ADMIN ou recruteur propriétaire ;</li>
 *   <li>tout le reste (accepter ou refuser une offre, modifier, fermer, statistiques) : ROLE_ADMIN.</li>
 * </ul>
 */
@Configuration
@Import(RevokedTokens.class)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                // Utilise le bean nommé « corsConfigurationSource » défini plus bas
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Page web du module (barre des modules + interface Job Board)
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/favicon.ico").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/jobs/matched").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/jobs/mine").hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/jobs/stats", "/api/jobs/stats/overview", "/api/jobs/review")
                        .hasAuthority("ROLE_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/jobs/applications/mine").hasAuthority("ROLE_STUDENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/jobs/applications/*").hasAuthority("ROLE_STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/jobs/*/skill-gap").hasAuthority("ROLE_STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/jobs", "/api/jobs/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/jobs").hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/jobs/*/apply").hasAuthority("ROLE_STUDENT")
                        // Candidatures d'une offre : l'admin, ou le recruteur propriétaire (vérifié par le service)
                        .requestMatchers(HttpMethod.GET, "/api/jobs/*/applications")
                        .hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/jobs/*/applications/*/status")
                        .hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        // Vivier de talents : voir les meilleurs étudiants d'une offre et les inviter (propriétaire ou admin)
                        .requestMatchers(HttpMethod.GET, "/api/jobs/*/talents")
                        .hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/jobs/*/talents/*/invite")
                        .hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        // Modifier, fermer ou rouvrir une offre : l'admin, ou le recruteur propriétaire (vérifié par le service)
                        .requestMatchers(HttpMethod.PUT, "/api/jobs/*").hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/jobs/*/close", "/api/jobs/*/reopen")
                        .hasAnyAuthority("ROLE_RECRUITER", "ROLE_ADMIN")
                        .requestMatchers("/api/jobs/**").hasAuthority("ROLE_ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter())));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(JobBoardProperties props, RevokedTokens revokedTokens) {
        SecretKey key = new SecretKeySpec(props.security().jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA512");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), revokedTokens));
        return decoder;
    }

    /** Les rôles sont dans le champ {@code roles} du jeton (ex. ["ROLE_STUDENT"]), déjà préfixés. */
    private JwtAuthenticationConverter jwtConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(JobBoardProperties props) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(props.cors().allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
