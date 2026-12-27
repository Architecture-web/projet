package com.skillquest.gateway;

import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Transmet la vraie adresse du client dans X-Forwarded-For et écrase celle qu'il aurait envoyée. auth-service s'en sert
 * pour limiter les tentatives de connexion par adresse.
 */
@Component
class ClientAddressFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange.mutate()
                .request(request -> request.headers(headers -> headers.set("X-Forwarded-For", address(exchange))))
                .build());
    }

    @Override
    public int getOrder() {
        return 0;
    }

    static String address(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        return remote == null || remote.getAddress() == null ? "inconnue" : remote.getAddress().getHostAddress();
    }
}
