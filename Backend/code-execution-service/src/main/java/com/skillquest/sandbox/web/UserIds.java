package com.skillquest.sandbox.web;

import java.util.List;
import java.util.UUID;

import com.skillquest.sandbox.exception.BadRequestException;

import org.springframework.security.oauth2.jwt.Jwt;

final class UserIds {

    private UserIds() {
    }

    /** L'identifiant utilisateur est le champ {@code sub} du JWT emis par auth-service ; null pour un visiteur. */
    static String from(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        try {
            return UUID.fromString(jwt.getSubject()).toString();
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BadRequestException("The token subject is not a valid user id");
        }
    }

    /** Role le plus eleve du champ {@code roles}, sans le prefixe ROLE_ ; null pour un visiteur. */
    static String roleOf(Jwt jwt) {
        List<String> roles = jwt == null ? null : jwt.getClaimAsStringList("roles");
        if (roles == null || roles.isEmpty()) {
            return null;
        }
        if (roles.contains("ROLE_ADMIN")) {
            return "ADMIN";
        }
        if (roles.contains("ROLE_INSTRUCTOR")) {
            return "INSTRUCTOR";
        }
        return roles.get(0).replaceFirst("^ROLE_", "");
    }
}
