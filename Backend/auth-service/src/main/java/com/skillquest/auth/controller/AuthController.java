package com.skillquest.auth.controller;

import com.skillquest.auth.dto.*;
import com.skillquest.auth.event.UserReportedAbuseEvent;
import com.skillquest.auth.messaging.AbuseReportListener;
import com.skillquest.auth.security.ApiAuthenticationFilter;
import com.skillquest.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Set<String> EMAIL_READERS = Set.of("ROLE_ADMIN", "ROLE_RECRUITER", ApiAuthenticationFilter.INTERNAL_ROLE);

    private final AuthService authService;
    private final AbuseReportListener abuseReportListener;

    private final boolean demoEndpointsEnabled;

    public AuthController(AuthService authService, AbuseReportListener abuseReportListener,
                          @Value("${app.demo-endpoints.enabled:false}") boolean demoEndpointsEnabled) {
        this.authService = authService;
        this.abuseReportListener = abuseReportListener;
        this.demoEndpointsEnabled = demoEndpointsEnabled;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        AuthResponse response = authService.login(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(response);
    }

    /**
     * Vérification d'e-mail par code OTP à 6 chiffres
     */
    @PostMapping("/verify-email")
    public ResponseEntity<AuthResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        AuthResponse response = authService.verifyEmail(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Renvoi d'un code OTP de vérification e-mail
     */
    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, Object>> resendVerification(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        Map<String, Object> response = authService.resendVerification(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(response);
    }

    /**
     * Authentification Sociale OAuth (Google, GitHub, Microsoft)
     */
    @PostMapping("/social")
    public ResponseEntity<AuthResponse> socialAuth(@Valid @RequestBody SocialAuthRequest request) {
        requireDemoEndpoints();
        AuthResponse response = authService.socialLogin(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Mot de passe oublié : demande d'envoi de lien
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        Map<String, Object> response = authService.forgotPassword(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(response);
    }

    /**
     * Réinitialisation de mot de passe avec le token
     */
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        Map<String, Object> response = authService.resetPassword(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse response = authService.refresh(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Déconnexion : révoque le refresh token en base et blackliste l'access token
     */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
        @RequestBody(required = false) RefreshTokenRequest request,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String refreshToken = (request != null) ? request.getRefreshToken() : null;
        String accessToken = (authHeader != null && authHeader.startsWith("Bearer "))
            ? authHeader.substring(7)
            : null;
        return ResponseEntity.ok(authService.logout(refreshToken, accessToken));
    }

    /** Routes de démonstration : ni preuve d'identité ni jeton, donc fermées sauf activation explicite. */
    private void requireDemoEndpoints() {
        if (!demoEndpointsEnabled) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Route de démonstration désactivée (DEMO_ENDPOINTS_ENABLED=true pour l'activer en local).");
        }
    }

    /**
     * Résumé d'un utilisateur, pour un utilisateur connecté ou un autre microservice (en-tête X-Internal-Key)
     */
    @GetMapping("/users/{id}/summary")
    public ResponseEntity<UserSummaryResponse> getUserSummary(@PathVariable("id") UUID id, Authentication caller) {
        boolean includeEmail = id.toString().equals(caller.getName()) || caller.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority).anyMatch(EMAIL_READERS::contains);
        UserSummaryResponse response = authService.getUserSummary(id, includeEmail);
        return ResponseEntity.ok(response);
    }

    /**
     * Endpoint utilitaire de test de simulation pour l'événement RabbitMQ
     */
    @PostMapping("/simulate/abuse-reported")
    public ResponseEntity<Map<String, Object>> simulateAbuseReport(@RequestBody UserReportedAbuseEvent event) {
        requireDemoEndpoints();
        abuseReportListener.onAbuseReported(event);
        return ResponseEntity.ok(Map.of(
            "status", "EVENT_CONSUMED",
            "message", "Événement UserReportedAbuseEvent consommé avec succès",
            "targetUserId", event.getTargetUserId()
        ));
    }
}
