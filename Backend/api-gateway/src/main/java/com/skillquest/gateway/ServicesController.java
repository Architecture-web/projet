package com.skillquest.gateway;

import java.util.List;

import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import reactor.core.publisher.Mono;

/** Noms des services en marche, lus dans Eureka : la barre des modules s'en sert pour afficher leur état. */
@RestController
class ServicesController {

    private final ReactiveDiscoveryClient discovery;

    ServicesController(ReactiveDiscoveryClient discovery) {
        this.discovery = discovery;
    }

    @GetMapping("/api/services")
    Mono<List<String>> runningServices() {
        return discovery.getServices().map(String::toLowerCase).distinct().sort().collectList();
    }
}
