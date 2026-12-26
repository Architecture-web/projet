package com.skillquest.auth.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Identifie l'appelant : utilisateur (JWT) ou autre microservice (en-tête X-Internal-Key). */
public class ApiAuthenticationFilter extends OncePerRequestFilter {

    public static final String INTERNAL_HEADER = "X-Internal-Key";
    public static final String INTERNAL_ROLE = "ROLE_INTERNAL";

    private final JwtProvider jwtProvider;
    private final byte[] internalKey;

    public ApiAuthenticationFilter(JwtProvider jwtProvider, String internalKey) {
        this.jwtProvider = jwtProvider;
        this.internalKey = internalKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String key = request.getHeader(INTERNAL_HEADER);
        String header = request.getHeader("Authorization");
        if (key != null && internalKey.length > 0
            && MessageDigest.isEqual(internalKey, key.getBytes(StandardCharsets.UTF_8))) {
            authenticate("internal", List.of(INTERNAL_ROLE));
        } else if (header != null && header.startsWith("Bearer ") && jwtProvider.validateToken(header.substring(7))) {
            Claims claims = jwtProvider.getClaims(header.substring(7));
            List<?> roles = claims.get("roles", List.class);
            authenticate(claims.getSubject(), roles == null ? List.of() : roles.stream().map(String::valueOf).toList());
        }
        chain.doFilter(request, response);
    }

    private static void authenticate(String principal, List<String> roles) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, AuthorityUtils.createAuthorityList(roles)));
    }
}
