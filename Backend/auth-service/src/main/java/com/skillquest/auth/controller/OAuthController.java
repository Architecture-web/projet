package com.skillquest.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.auth.dto.AuthResponse;
import com.skillquest.auth.service.OAuthExchangeService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

@RestController
@RequestMapping("/api/auth/oauth")
public class OAuthController {

    private final OAuthExchangeService oAuthExchangeService;
    private final ObjectMapper objectMapper;

    @Value("${app.oauth.github.client-id:}")
    private String githubClientId;

    @Value("${app.oauth.google.client-id:}")
    private String googleClientId;

    public OAuthController(OAuthExchangeService oAuthExchangeService, ObjectMapper objectMapper) {
        this.oAuthExchangeService = oAuthExchangeService;
        this.objectMapper = objectMapper;
    }

    /**
     * Vérifie la disponibilité des fournisseurs OAuth configurés
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Boolean>> getOAuthStatus() {
        return ResponseEntity.ok(Map.of(
            "github", isConfigured(githubClientId),
            "google", isConfigured(googleClientId)
        ));
    }

    private boolean isConfigured(String clientId) {
        return clientId != null
            && !clientId.isBlank()
            && !clientId.contains("VOTRE_")
            && !clientId.contains("YOUR_");
    }

    /**
     * Redirige l'utilisateur vers la page officielle du fournisseur (Google ou GitHub)
     */
    @GetMapping("/{provider}/authorize")
    public void redirectToProvider(@PathVariable String provider, HttpServletResponse response) throws IOException {
        String authorizeUrl = oAuthExchangeService.buildAuthorizeUrl(provider);
        response.sendRedirect(authorizeUrl);
    }

    /**
     * Callback officiel GitHub
     */
    @GetMapping("/github/callback")
    public void handleGitHubCallback(@RequestParam(required = false) String code, HttpServletResponse response) throws IOException {
        finishLogin(code, oAuthExchangeService::processGitHubCallback, response);
    }

    /**
     * Callback officiel Google
     */
    @GetMapping("/google/callback")
    public void handleGoogleCallback(@RequestParam(required = false) String code, HttpServletResponse response) throws IOException {
        finishLogin(code, oAuthExchangeService::processGoogleCallback, response);
    }

    /** En cas de refus, retour à l'accueil avec un code d'erreur : la page affiche le message correspondant. */
    private void finishLogin(String code, Function<String, AuthResponse> exchange, HttpServletResponse response) throws IOException {
        if (code == null) {
            response.sendRedirect("/index.html?oauth_error=cancelled");
            return;
        }
        AuthResponse authResponse;
        try {
            authResponse = exchange.apply(code);
        } catch (ResponseStatusException ex) {
            String error = switch (ex.getStatusCode().value()) {
                case 403 -> "blocked";
                case 409 -> "unverified";
                default -> "failed";
            };
            response.sendRedirect("/index.html?oauth_error=" + error);
            return;
        }
        redirectToFrontend(authResponse, response);
    }

    private void redirectToFrontend(AuthResponse authResponse, HttpServletResponse response) throws IOException {
        String userJson = objectMapper.writeValueAsString(authResponse);
        Set<String> roles = authResponse.getRoles() != null ? authResponse.getRoles() : Set.of();
        String targetPage = roles.contains("ROLE_ADMIN") ? "/dashboard-admin.html"
            : roles.contains("ROLE_RECRUITER") ? "/dashboard-recruiter.html"
            : "/dashboard-student.html";

        String redirectUrl = targetPage + "?oauth_success=true"
            + "&token=" + URLEncoder.encode(authResponse.getAccessToken(), StandardCharsets.UTF_8)
            + "&refresh=" + URLEncoder.encode(authResponse.getRefreshToken(), StandardCharsets.UTF_8)
            + "&user=" + URLEncoder.encode(userJson, StandardCharsets.UTF_8);

        response.sendRedirect(redirectUrl);
    }
}

