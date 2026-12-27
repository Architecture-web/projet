package com.skillquest.gateway;

import java.net.ConnectException;

import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;

import reactor.core.publisher.Mono;

/**
 * Un service arrêté brutalement reste quelques secondes dans Eureka : la connexion échoue. Répond alors 503
 * (momentanément indisponible), comme pour un service absent d'Eureka, au lieu de 500.
 */
@Component
@Order(-2) // avant le gestionnaire d'erreurs de Spring Boot, qui écrit la réponse
class UnreachableServiceHandler implements WebExceptionHandler {

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        return Mono.error(error instanceof ConnectException
                ? new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Service momentanément indisponible", error)
                : error);
    }
}
