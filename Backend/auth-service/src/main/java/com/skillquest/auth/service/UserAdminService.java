package com.skillquest.auth.service;

import com.skillquest.auth.dto.AdminUserPage;
import com.skillquest.auth.dto.AdminUserResponse;
import com.skillquest.auth.model.AccountStatus;
import com.skillquest.auth.model.AuthProvider;
import com.skillquest.auth.model.RoleCode;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Gestion des comptes par l'administrateur, quel que soit leur mode d'inscription. */
@Service
public class UserAdminService {

    private static final Logger log = LoggerFactory.getLogger(UserAdminService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final String EMAIL_VERIFIED = "emailVerified";

    private final UserRepository userRepository;
    private final SessionService sessionService;

    public UserAdminService(UserRepository userRepository, SessionService sessionService) {
        this.userRepository = userRepository;
        this.sessionService = sessionService;
    }

    @Transactional(readOnly = true)
    public AdminUserPage search(String text, AuthProvider provider, AccountStatus status, int page, int size) {
        Specification<User> filter = Specification.where(contains(text)).and(hasProvider(provider)).and(hasStatus(status));
        Page<User> found = userRepository.findAll(filter, PageRequest.of(Math.max(page, 0),
            Math.min(Math.max(size, 1), MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));

        Map<AccountStatus, Long> byStatus = new EnumMap<>(AccountStatus.class);
        for (AccountStatus value : AccountStatus.values()) {
            byStatus.put(value, userRepository.count(hasStatus(value)));
        }
        Map<AuthProvider, Long> byProvider = new EnumMap<>(AuthProvider.class);
        for (AuthProvider value : AuthProvider.values()) {
            byProvider.put(value, userRepository.count(hasProvider(value)));
        }
        return new AdminUserPage(found.map(AdminUserResponse::of).getContent(), found.getNumber(), found.getTotalPages(),
            found.getTotalElements(), byStatus, byProvider);
    }

    @Transactional
    public AdminUserResponse block(UUID id, String reason, String adminId) {
        User user = find(id);
        // Évite aussi qu'un administrateur se bloque lui-même
        if (user.getRoles().stream().anyMatch(role -> role.getCode() == RoleCode.ROLE_ADMIN)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un compte administrateur ne peut pas être bloqué.");
        }
        if (!user.isBlocked()) {
            user.block(reason == null || reason.isBlank() ? null : reason.trim());
            userRepository.save(user);
            log.warn("Compte {} bloqué par l'administrateur {}", id, adminId);
        }
        sessionService.closeAll(user);
        return AdminUserResponse.of(user);
    }

    @Transactional
    public AdminUserResponse unblock(UUID id, String adminId) {
        User user = find(id);
        if (user.isBlocked()) {
            user.unblock();
            userRepository.save(user);
            log.warn("Compte {} débloqué par l'administrateur {}", id, adminId);
        }
        return AdminUserResponse.of(user);
    }

    private User find(UUID id) {
        return userRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
    }

    /** Texte recherché dans le nom complet et l'e-mail. */
    private static Specification<User> contains(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String pattern = "%" + text.trim().toLowerCase(Locale.ROOT).replaceAll("([\\\\%_])", "\\\\$1") + "%";
        return (user, query, cb) -> cb.or(
            cb.like(cb.lower(user.get("email")), pattern, '\\'),
            cb.like(cb.lower(cb.concat(cb.concat(user.get("firstName"), " "), user.get("lastName"))), pattern, '\\'));
    }

    private static Specification<User> hasProvider(AuthProvider provider) {
        return provider == null ? null : (user, query, cb) -> cb.equal(user.get("provider"), provider);
    }

    /** Même règle que {@link AccountStatus#of(User)}, en SQL. */
    private static Specification<User> hasStatus(AccountStatus status) {
        if (status == null) {
            return null;
        }
        return (user, query, cb) -> {
            var blocked = cb.or(cb.isNotNull(user.get("blockedAt")),
                cb.and(cb.isFalse(user.get("isActive")), cb.isTrue(user.get(EMAIL_VERIFIED))));
            return switch (status) {
                case BLOCKED -> blocked;
                case PENDING -> cb.and(cb.not(blocked), cb.isFalse(user.get(EMAIL_VERIFIED)));
                case ACTIVE -> cb.and(cb.not(blocked), cb.isTrue(user.get(EMAIL_VERIFIED)));
            };
        };
    }
}
