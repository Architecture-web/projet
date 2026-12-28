package com.skillquest.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.Date;
import java.util.stream.Collectors;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/** La vraie gateway devant un faux service, qui répond avec la requête reçue. Ni Eureka ni Redis nécessaires. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {"eureka.client.enabled=false",
        "spring.data.redis.port=1"})
class GatewayTest {

    private static final DisposableServer BACKEND = HttpServer.create().port(0)
            .handle((request, response) -> response.sendString(Mono.just(request.method() + " " + request.uri() + "\n"
                    + request.requestHeaders().entries().stream()
                            .map(h -> h.getKey().toLowerCase() + "=" + h.getValue()).collect(Collectors.joining("\n")))))
            .bindNow();

    @Autowired WebTestClient client;
    @LocalServerPort int port;
    @Value("${gateway.jwt-secret}") String secret;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        String instances = "spring.cloud.discovery.client.simple.instances.";
        for (String name : new String[] {"auth-service", "course-service", "code-execution-service",
                "gamification-service", "job-board-service",
                "job-notification-service"}) {
            registry.add(instances + name + "[0].uri", () -> "http://localhost:" + BACKEND.port());
        }
        // Encore inscrit, mais plus rien n'écoute à cette adresse
        registry.add(instances + "notification-service[0].uri", () -> "http://localhost:19");
    }

    @AfterAll
    static void stop() {
        BACKEND.disposeNow();
    }

    private String token(Instant expiry) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512),
                new JWTClaimsSet.Builder().subject("user-1").expirationTime(Date.from(expiry)).build());
        jwt.sign(new MACSigner(secret));
        return "Bearer " + jwt.serialize();
    }

    private String validToken() throws Exception {
        return token(Instant.now().plusSeconds(60));
    }

    private int status(HttpMethod method, String path, String authorization) {
        return client.method(method).uri(URI.create("http://localhost:" + port + path)) // URI : envoyé tel quel
                .headers(h -> { if (authorization != null) h.set(HttpHeaders.AUTHORIZATION, authorization); })
                .exchange().returnResult(String.class).getStatus().value();
    }

    @Test
    void publicPagesAndDataNeedNoToken() {
        for (String path : new String[] {"/", "/index.html", "/session.js", "/api/jobs", "/api/jobs/1", "/api/courses", "/api/courses/1",
                "/api/gamification/leaderboard", "/api/certifications/1/verify", "/api/auth/oauth/status"}) {
            assertThat(status(HttpMethod.GET, path, null)).as(path).isEqualTo(200);
        }
    }

    @Test
    void privateRoutesNeedAValidToken() throws Exception {
        for (String path : new String[] {"/api/quizzes", "/api/admin/players", "/api/jobs/applications/mine",
                "/api/job-notifications", "/api/submissions", "/api/exercises/1/test-cases"}) {
            assertThat(status(HttpMethod.GET, path, null)).as(path).isEqualTo(401);
            assertThat(status(HttpMethod.GET, path, token(Instant.now().minusSeconds(600)))).as(path).isEqualTo(401);
            assertThat(status(HttpMethod.GET, path, validToken())).as(path).isEqualTo(200);
        }
        assertThat(status(HttpMethod.POST, "/api/jobs", null)).isEqualTo(401);
        assertThat(status(HttpMethod.POST, "/api/courses", null)).isEqualTo(401);
    }

    @Test
    void logoutWorksWithAnExpiredToken() throws Exception {
        assertThat(status(HttpMethod.POST, "/api/auth/logout", token(Instant.now().minusSeconds(600)))).isEqualTo(200);
    }

    @Test
    void internalRoutesAreClosedEvenForAUser() throws Exception {
        assertThat(status(HttpMethod.POST, "/api/notifications/direct-email", validToken())).isEqualTo(403);
        assertThat(status(HttpMethod.POST, "/api/notifications/%64irect-email", validToken())).isEqualTo(403);
        assertThat(status(HttpMethod.POST, "/api/gamification/profiles", validToken())).isEqualTo(403);
        assertThat(status(HttpMethod.GET, "/actuator/env", null)).isEqualTo(401);
    }

    @Test
    void forgedInternalHeadersNeverReachTheServices() {
        client.get().uri("/api/auth/users/1/summary").header("X-Internal-Key", "k").header("X-Forwarded-For", "6.6.6.6")
                .header("Forwarded", "for=6.6.6.6").exchange().expectStatus().isOk()
                .expectBody(String.class).value(received -> assertThat(received)
                        .doesNotContain("x-internal-key").doesNotContain("6.6.6.6").contains("x-forwarded-for=127.0.0.1", "host=localhost:" + port));
    }

    @Test
    void jobNotificationsAreRewrittenToTheirInternalAddress() throws Exception {
        client.put().uri("/api/job-notifications/42/read").header(HttpHeaders.AUTHORIZATION, validToken()).exchange()
                .expectBody(String.class).value(received -> assertThat(received).startsWith("PUT /api/notifications/42/read"));
        client.get().uri("/api/job-notifications").header(HttpHeaders.AUTHORIZATION, validToken()).exchange()
                .expectBody(String.class).value(received -> assertThat(received).startsWith("GET /api/notifications\n"));
    }

    @Test
    void corsAllowsOnlyKnownSites() {
        client.get().uri("/api/jobs").header(HttpHeaders.ORIGIN, "http://localhost:8081").exchange()
                .expectStatus().isOk().expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:8081")
                .expectBody(String.class).value(received -> assertThat(received).doesNotContain("origin="));
        client.get().uri("/api/jobs").header(HttpHeaders.ORIGIN, "http://evil.example").exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void aStoppedServiceGives503() throws Exception {
        assertThat(status(HttpMethod.GET, "/api/notifications", validToken())).isEqualTo(503);
    }

    @Test
    void runningServicesArePublic() {
        client.get().uri("/api/services").exchange().expectStatus().isOk()
                .expectBody(String[].class).value(names -> assertThat(names).contains("auth-service", "job-board-service"));
    }
}
