package com.skillquest.notification.web;

import java.util.List;
import java.util.UUID;

import com.skillquest.notification.dto.NotificationView;
import com.skillquest.notification.service.NotificationService;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Historique des alertes de l'utilisateur connecté. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<NotificationView> history(@AuthenticationPrincipal Jwt jwt) {
        return notifications.history(userIdOf(jwt));
    }

    @PutMapping("/{id}/read")
    public NotificationView markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return notifications.markRead(userIdOf(jwt), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));
    }

    /** L'identifiant utilisateur est le champ {@code sub} du JWT émis par auth-service. */
    private static UUID userIdOf(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton sans identifiant utilisateur valide");
        }
    }
}
