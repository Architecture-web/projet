package com.skillquest.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/** Limite de requêtes : un compteur par utilisateur connecté, sinon par adresse IP. */
@Component
@Primary
class ClientKeyResolver implements KeyResolver {

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        return exchange.getPrincipal()
                .map(user -> "user:" + user.getName())
                .defaultIfEmpty("ip:" + ClientAddressFilter.address(exchange));
    }
}
