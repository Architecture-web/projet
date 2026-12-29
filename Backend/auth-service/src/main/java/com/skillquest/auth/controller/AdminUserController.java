package com.skillquest.auth.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.UserRepository;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Administration des comptes (réservée au rôle ROLE_ADMIN, voir SecurityConfig) :
 * liste des comptes avec leurs rôles, suspension et réactivation.
 */
@RestController
@RequestMapping("/api/auth/admin/users")
public class AdminUserController {

    private final UserRepository userRepository;

    public AdminUserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Tous les comptes, les plus récents d'abord. */
    @GetMapping
    @Transactional(readOnly = true)
    public List<AdminUserView> list() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(AdminUserView::from)
                .toList();
    }

    /** Suspend ou réactive un compte. Un compte suspendu ne peut plus se connecter. */
    @PatchMapping("/{id}/status")
    @Transactional
    public AdminUserView setStatus(@PathVariable("id") UUID id,
                                   @RequestBody StatusRequest request,
                                   Authentication caller) {
        if (request == null || request.active() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le champ 'active' est obligatoire");
        }
        if (id.toString().equals(caller.getName()) && !request.active()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas suspendre votre propre compte");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable"));
        user.setIsActive(request.active());
        return AdminUserView.from(userRepository.save(user));
    }

    public record StatusRequest(Boolean active) {
    }

    public record AdminUserView(UUID id, String email, String fullName, String provider, List<String> roles,
                                boolean active, boolean emailVerified, int reportCount, Instant createdAt) {

        static AdminUserView from(User u) {
            List<String> roles = u.getRoles().stream()
                    .map(r -> r.getCode().name())
                    .sorted()
                    .toList();
            return new AdminUserView(
                    u.getId(),
                    u.getEmail(),
                    u.getFullName(),
                    u.getProvider().name(),
                    roles,
                    Boolean.TRUE.equals(u.getIsActive()),
                    Boolean.TRUE.equals(u.getEmailVerified()),
                    u.getReportCount() == null ? 0 : u.getReportCount(),
                    u.getCreatedAt());
        }
    }
}
