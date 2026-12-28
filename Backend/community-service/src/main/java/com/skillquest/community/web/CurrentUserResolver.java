package com.skillquest.community.web;

import com.skillquest.community.config.CommunityProperties;
import com.skillquest.community.exception.BadRequestException;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Résout l'identifiant de l'utilisateur courant dans l'ordre :
 * 1) claim {@code sub} du JWT validé,
 * 2) en-tête {@code X-User-Id} injecté par l'API Gateway,
 * 3) identifiant explicite fourni dans la requête (uniquement en mode dev/démo sans auth obligatoire).
 */
@Component
public class CurrentUserResolver {

    private final CommunityProperties props;

    public CurrentUserResolver(CommunityProperties props) {
        this.props = props;
    }

    public String resolveUserId(Authentication authentication, String gatewayUserIdHeader, String bodyUserId) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            String sub = jwt.getSubject();
            if (sub != null && !sub.isBlank()) {
                return sub;
            }
        }
        if (gatewayUserIdHeader != null && !gatewayUserIdHeader.isBlank()) {
            return gatewayUserIdHeader.trim();
        }
        if (!props.security().requireAuth() && bodyUserId != null && !bodyUserId.isBlank()) {
            return bodyUserId.trim();
        }
        throw new BadRequestException("Identifiant utilisateur introuvable (fournir un JWT Bearer, X-User-Id ou un ID explicite)");
    }

    public String resolveOptionalUserId(Authentication authentication, String gatewayUserIdHeader) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        if (gatewayUserIdHeader != null && !gatewayUserIdHeader.isBlank()) {
            return gatewayUserIdHeader.trim();
        }
        return null;
    }
}
