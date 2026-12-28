package com.skillquest.mentorship.web;

import com.skillquest.mentorship.exception.BadRequestException;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserResolver {

    public String resolveUserId(Authentication authentication, String gatewayUserId, String fallbackBodyUserId) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt && jwt.getSubject() != null) {
            return jwt.getSubject();
        }
        if (gatewayUserId != null && !gatewayUserId.isBlank()) {
            return gatewayUserId.trim();
        }
        if (fallbackBodyUserId != null && !fallbackBodyUserId.isBlank()) {
            return fallbackBodyUserId.trim();
        }
        throw new BadRequestException("Identifiant utilisateur requis (JWT, header X-User-Id ou champ userId)");
    }
}
