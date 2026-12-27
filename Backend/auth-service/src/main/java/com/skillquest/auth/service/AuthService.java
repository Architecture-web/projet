package com.skillquest.auth.service;

import com.skillquest.auth.dto.*;
import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.event.UserCreated;
import com.skillquest.auth.event.UserReportedAbuseEvent;
import com.skillquest.auth.model.*;
import com.skillquest.auth.repository.AbuseReportRepository;
import com.skillquest.auth.repository.PasswordResetTokenRepository;
import com.skillquest.auth.repository.RefreshTokenRepository;
import com.skillquest.auth.repository.RoleRepository;
import com.skillquest.auth.repository.UserRepository;
import com.skillquest.auth.security.JwtProvider;
import com.skillquest.auth.security.LoginAttemptService;
import com.skillquest.auth.security.TokenBlacklistService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import io.jsonwebtoken.Claims;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final AbuseReportRepository abuseReportRepository;
    private final ApplicationEventPublisher events;
    private final EmailService emailService;
    private final LoginAttemptService loginAttemptService;
    private final TokenBlacklistService tokenBlacklistService;
    private final SessionService sessionService;
    private final long refreshTokenExpirationMs;

    public AuthService(
        UserRepository userRepository,
        RoleRepository roleRepository,
        RefreshTokenRepository refreshTokenRepository,
        PasswordResetTokenRepository passwordResetTokenRepository,
        PasswordEncoder passwordEncoder,
        JwtProvider jwtProvider,
        AbuseReportRepository abuseReportRepository,
        ApplicationEventPublisher events,
        EmailService emailService,
        LoginAttemptService loginAttemptService,
        TokenBlacklistService tokenBlacklistService,
        SessionService sessionService,
        @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshTokenExpirationMs
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.abuseReportRepository = abuseReportRepository;
        this.events = events;
        this.emailService = emailService;
        this.loginAttemptService = loginAttemptService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.sessionService = sessionService;
        this.refreshTokenExpirationMs = refreshTokenExpirationMs;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        rejectAdminRole(request.getRole());
        if (userRepository.existsByEmail(request.getEmail().toLowerCase().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un compte existe déjà avec cette adresse e-mail.");
        }

        User user = new User(
            request.getEmail().toLowerCase().trim(),
            passwordEncoder.encode(request.getPassword()),
            request.getFirstName().trim(),
            request.getLastName().trim()
        );
        user.setAvatarUrl(randomAvatar());

        RoleCode requestedRoleCode = request.getRole() != null ? request.getRole() : RoleCode.ROLE_STUDENT;
        Role role = roleRepository.findByCode(requestedRoleCode)
            .orElseGet(() -> roleRepository.save(new Role(requestedRoleCode, "Rôle " + requestedRoleCode.name())));
        user.addRole(role);

        String otpCode = newCode();
        user.setIsActive(false);
        user.setEmailVerified(false);
        user.setVerificationCodeHash(hashToken(otpCode));
        user.setVerificationCodeExpiry(Instant.now().plusSeconds(900)); // 15 minutes

        User savedUser = saveNew(user);
        log.info("Utilisateur enregistré (en attente de vérification e-mail) : id={}", savedUser.getId());

        // Après l'enregistrement : une inscription refusée ne doit envoyer aucun code
        emailService.sendVerificationEmail(savedUser.getEmail(), otpCode);

        // Profil joueur (REST) et UserRegisteredEvent (RabbitMQ), une fois la transaction validée
        events.publishEvent(new UserCreated(savedUser.getId()));

        AuthResponse response = new AuthResponse();
        response.setUserId(savedUser.getId());
        response.setEmail(savedUser.getEmail());
        response.setFullName(savedUser.getFullName());
        response.setProvider(savedUser.getProvider().name());
        response.setRoles(Set.of(requestedRoleCode.name()));
        response.setRequiresVerification(true);
        response.setMessage("Compte créé ! Un code de vérification à 6 chiffres a été envoyé à " + savedUser.getEmail() + ".");
        return response;
    }

    @Transactional
    public AuthResponse verifyEmail(VerifyEmailRequest request) {
        String email = request.getEmail().toLowerCase().trim();
        String attemptKey = "verify:" + email;
        loginAttemptService.checkCodeAllowed(attemptKey);
        // Même réponse pour un compte inconnu, déjà vérifié, un code faux ou expiré : rien n'est révélé
        User user = userRepository.findByEmail(email)
            .filter(u -> !Boolean.TRUE.equals(u.getEmailVerified()))
            .filter(u -> !u.isBlocked()) // vérifier son e-mail ne débloque pas un compte
            .filter(u -> u.getVerificationCodeHash() != null && u.getVerificationCodeExpiry() != null)
            .filter(u -> Instant.now().isBefore(u.getVerificationCodeExpiry()))
            .filter(u -> u.getVerificationCodeHash().equals(hashToken(request.getCode().trim())))
            .orElseThrow(() -> {
                loginAttemptService.recordFailedCode(attemptKey);
                return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Code invalide ou expiré. Vérifiez le code ou demandez-en un nouveau.");
            });

        loginAttemptService.resetCodeAttempts(attemptKey);
        user.setEmailVerified(true);
        user.setIsActive(true);
        user.setVerificationCodeHash(null);
        user.setVerificationCodeExpiry(null);
        userRepository.save(user);

        log.info("Adresse e-mail vérifiée avec succès pour {}", user.getEmail());
        return generateTokensForUser(user);
    }

    @Transactional
    public Map<String, Object> resendVerification(ForgotPasswordRequest request, String clientIp) {
        String email = request.getEmail().toLowerCase().trim();
        loginAttemptService.checkResetRateLimit(email, clientIp);

        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (!Boolean.TRUE.equals(user.getEmailVerified()) && !user.isBlocked()) {
                String otpCode = newCode();
                user.setVerificationCodeHash(hashToken(otpCode));
                user.setVerificationCodeExpiry(Instant.now().plusSeconds(900));
                userRepository.save(user);
                emailService.sendVerificationEmail(user.getEmail(), otpCode);
            }
        }

        return Map.of(
            "success", true,
            "message", "Si ce compte est en attente de vérification, un nouveau code à 6 chiffres a été envoyé."
        );
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String clientIp) {
        String email = request.getEmail().toLowerCase().trim();
        loginAttemptService.checkLoginAllowed(email, clientIp);

        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            loginAttemptService.recordFailedLogin(email, clientIp);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants invalides");
        }

        User user = userOpt.get();
        if (user.getPasswordHash() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Ce compte a été créé avec " + user.getProvider() + ". Veuillez vous connecter via ce service.");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            loginAttemptService.recordFailedLogin(email, clientIp);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants invalides");
        }

        // L'état du compte n'est révélé qu'à la personne qui connaît le mot de passe
        rejectBlocked(user);
        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Veuillez vérifier votre adresse e-mail avec le code à 6 chiffres envoyé avant de vous connecter.");
        }

        loginAttemptService.resetLoginAttempts(email);
        return generateTokensForUser(user);
    }

    /**
     * Authentification / Inscription Sociale OAuth (Google, GitHub, Microsoft)
     */
    @Transactional
    public AuthResponse socialLogin(SocialAuthRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        Optional<User> existingUserOpt = userRepository.findByEmail(cleanEmail);

        User user;
        boolean isNewUser = false;

        if (existingUserOpt.isPresent()) {
            user = existingUserOpt.get();
            rejectBlocked(user);
            if (!Boolean.TRUE.equals(user.getIsActive())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Un compte existe déjà avec cette adresse : vérifiez-la d'abord avec le code reçu par e-mail.");
            }
            if (user.getAvatarUrl() == null && request.getAvatarUrl() != null) {
                user.setAvatarUrl(request.getAvatarUrl());
                userRepository.save(user);
            }
        } else {
            // Création automatique à la première connexion OAuth
            user = new User(
                cleanEmail,
                request.getFirstName().trim(),
                request.getLastName().trim(),
                request.getProvider(),
                request.getProviderId(),
                request.getAvatarUrl() != null ? request.getAvatarUrl() : randomAvatar()
            );

            rejectAdminRole(request.getRole());
            RoleCode roleCode = request.getRole() != null ? request.getRole() : RoleCode.ROLE_STUDENT;
            Role role = roleRepository.findByCode(roleCode)
                .orElseGet(() -> roleRepository.save(new Role(roleCode, "Rôle " + roleCode.name())));
            user.addRole(role);

            user = saveNew(user);
            isNewUser = true;
            events.publishEvent(new UserCreated(user.getId()));
        }

        log.info("Connexion sociale réussie : provider={}, email={}, isNew={}", request.getProvider(), user.getEmail(), isNewUser);
        return generateTokensForUser(user);
    }

    /**
     * Mot de passe oublié : Génère un token temporaire de réinitialisation
     */
    @Transactional
    public Map<String, Object> forgotPassword(ForgotPasswordRequest request, String clientIp) {
        String email = request.getEmail().toLowerCase().trim();
        loginAttemptService.checkResetRateLimit(email, clientIp);
        // Même réponse pour tous : ne révèle ni l'existence du compte ni son mode de connexion
        Map<String, Object> answer = Map.of(
            "success", true,
            "message", "Si un compte avec mot de passe est associé à cette adresse, un e-mail de réinitialisation a été envoyé."
        );
        Optional<User> userOpt = userRepository.findByEmail(email).filter(u -> u.getPasswordHash() != null);
        if (userOpt.isEmpty()) {
            return answer;
        }
        User user = userOpt.get();

        String rawToken = newCode();
        String hashedToken = hashToken(email + ":" + rawToken);
        Instant expiryDate = Instant.now().plusSeconds(900); // Valide 15 minutes
        PasswordResetToken resetToken = passwordResetTokenRepository.findByUser(user)
            .orElseGet(() -> new PasswordResetToken(hashedToken, user, expiryDate));
        resetToken.setToken(hashedToken);
        resetToken.setExpiryDate(expiryDate);
        resetToken.setIsUsed(false);
        passwordResetTokenRepository.save(resetToken);

        emailService.sendPasswordResetEmail(user.getEmail(), rawToken);
        return answer;
    }

    /**
     * Validation du reset token et application du nouveau mot de passe
     */
    @Transactional
    public Map<String, Object> resetPassword(ResetPasswordRequest request) {
        // Le code n'a que 6 chiffres : il est lié à l'e-mail et le nombre d'essais par compte est limité
        String email = request.getEmail().toLowerCase().trim();
        String attemptKey = "reset:" + email;
        loginAttemptService.checkCodeAllowed(attemptKey);
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(hashToken(email + ":" + request.getToken().trim()))
            .orElseThrow(() -> {
                loginAttemptService.recordFailedCode(attemptKey);
                return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code de réinitialisation invalide.");
            });

        if (resetToken.isExpired() || Boolean.TRUE.equals(resetToken.getIsUsed())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce code a expiré ou a déjà été utilisé.");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        resetToken.setIsUsed(true);
        passwordResetTokenRepository.save(resetToken);
        loginAttemptService.resetCodeAttempts(attemptKey);
        loginAttemptService.resetLoginAttempts(email);
        // Les sessions ouvertes avec l'ancien mot de passe ne doivent pas survivre
        refreshTokenRepository.revokeAllByUser(user);

        log.info("Mot de passe mis à jour avec succès pour l'utilisateur {}", user.getEmail());
        return Map.of(
            "success", true,
            "message", "Votre mot de passe a été modifié avec succès. Vous pouvez maintenant vous connecter."
        );
    }

    /** Code à 6 chiffres envoyé par e-mail. */
    private static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private static String avatarFor(UUID seed) {
        return "https://api.dicebear.com/7.x/bottts/svg?seed=" + seed;
    }

    private static String randomAvatar() {
        return avatarFor(UUID.randomUUID());
    }

    /** Les anciens comptes ont leur e-mail dans l'adresse de l'avatar : elle est remplacée pour ne pas le divulguer. */
    private static String avatarOf(User user) {
        String url = user.getAvatarUrl();
        return url == null || url.contains(user.getEmail()) ? avatarFor(user.getId()) : url;
    }

    private User saveNew(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // Deux inscriptions simultanées avec la même adresse : la seconde est refusée par la base
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un compte existe déjà avec cette adresse e-mail.");
        }
    }

    private static void rejectBlocked(User user) {
        if (user.isBlocked()) {
            String reason = user.getBlockedReason();
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Ce compte est bloqué." + (reason == null ? "" : " Motif : " + reason));
        }
    }

    /** Un compte administrateur ne se crée jamais par une route publique (voir DataInitializer). */
    private static void rejectAdminRole(RoleCode role) {
        if (role == RoleCode.ROLE_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le rôle administrateur ne peut pas être demandé à l'inscription.");
        }
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken refreshToken = refreshTokenRepository.findByTokenForUpdate(hashToken(request.getRefreshToken()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Refresh token invalide"));

        User user = refreshToken.getUser();
        if (Boolean.TRUE.equals(refreshToken.getIsRevoked())) {
            // Détection de réutilisation d'un refresh token déjà tourné/révoqué
            refreshTokenRepository.revokeAllByUser(user);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Refresh token révoqué — session invalidée par sécurité.");
        }

        if (refreshToken.isExpired()) {
            refreshTokenRepository.delete(refreshToken);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Refresh token expiré");
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Compte suspendu");
        }

        // Rotation : révoquer l'ancien refresh token et en générer un nouveau
        refreshToken.setIsRevoked(true);
        refreshTokenRepository.save(refreshToken);

        return generateTokensForUser(user);
    }

    @Transactional
    public Map<String, Object> logout(String refreshTokenValue, String accessToken) {
        if (refreshTokenValue != null && !refreshTokenValue.isBlank()) {
            refreshTokenRepository.findByToken(hashToken(refreshTokenValue)).ifPresent(rt -> {
                rt.setIsRevoked(true);
                refreshTokenRepository.save(rt);
            });
        }
        if (accessToken != null && !accessToken.isBlank()) {
            try {
                Claims claims = jwtProvider.getClaims(accessToken);
                Instant expiresAt = claims.getExpiration().toInstant();
                tokenBlacklistService.blacklist(accessToken, expiresAt);
                if (claims.getId() != null) {
                    events.publishEvent(new TokenRevokedEvent(claims.getId(), expiresAt));
                }
            } catch (Exception ignored) {
                // Token déjà expiré ou invalide : rien à blacklister
            }
        }
        return Map.of(
            "success", true,
            "message", "Déconnexion réussie. Session et jetons révoqués."
        );
    }

    /** L'e-mail n'est renvoyé que si l'appelant y a droit. */
    @Transactional(readOnly = true)
    public UserSummaryResponse getUserSummary(UUID userId, boolean includeEmail) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        Set<String> roleCodes = user.getRoles().stream()
            .map(r -> r.getCode().name())
            .collect(Collectors.toSet());

        String avatar = avatarOf(user);
        return new UserSummaryResponse(user.getId(), user.getFullName(), includeEmail ? user.getEmail() : null, roleCodes, user.getIsActive(), avatar);
    }

    @Transactional
    public void handleUserReportedAbuse(UserReportedAbuseEvent event) {
        UUID target = event.getTargetUserId();
        if (target.toString().equals(event.getReporterId())
            || abuseReportRepository.existsByTargetUserIdAndReporterId(target, event.getReporterId())) {
            log.info("[RabbitMQ] Signalement ignoré (déjà reçu ou auto-signalement) pour {}", target);
            return;
        }
        userRepository.findById(target).ifPresent(user -> {
            abuseReportRepository.save(new AbuseReport(target, event.getReporterId(), event.getReason()));
            user.incrementReportCount();
            userRepository.save(user);
            log.warn("[RabbitMQ] Signalement n°{} enregistré pour {}", user.getReportCount(), target);
            if (!Boolean.TRUE.equals(user.getIsActive())) {
                sessionService.closeAll(user);
                log.warn("Compte {} suspendu après {} signalements", target, user.getReportCount());
            }
        });
    }

    private AuthResponse generateTokensForUser(User user) {
        Set<String> roleCodes = user.getRoles().stream()
            .map(r -> r.getCode().name())
            .collect(Collectors.toSet());

        String accessToken = jwtProvider.generateAccessToken(user.getId(), user.getEmail(), roleCodes);

        String rawRefreshToken = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        Instant expiryDate = Instant.now().plusMillis(refreshTokenExpirationMs);
        RefreshToken refreshToken = new RefreshToken(hashToken(rawRefreshToken), user, expiryDate);
        Claims claims = jwtProvider.getClaims(accessToken);
        refreshToken.setAccessToken(claims.getId(), claims.getExpiration().toInstant());
        refreshTokenRepository.save(refreshToken);

        String redirectUrl = determineRedirectUrl(roleCodes);
        String avatar = avatarOf(user);

        return new AuthResponse(
            accessToken,
            rawRefreshToken,
            user.getId(),
            user.getEmail(),
            user.getFullName(),
            avatar,
            user.getProvider().name(),
            roleCodes,
            redirectUrl
        );
    }

    /**
     * Redirection intelligente selon le rôle RBAC du compte
     */
    private String determineRedirectUrl(Set<String> roles) {
        if (roles.contains(RoleCode.ROLE_RECRUITER.name())) {
            return "/dashboard/recruiter"; // Espace gestion d'offres et candidatures
        } else if (roles.contains(RoleCode.ROLE_INSTRUCTOR.name())) {
            return "/dashboard/instructor"; // Espace création de cours et exercices
        } else if (roles.contains(RoleCode.ROLE_ADMIN.name())) {
            return "/dashboard/admin"; // Espace administration et métriques
        }
        return "/dashboard/student"; // Espace par défaut : cours, sandbox et badges
    }
}
