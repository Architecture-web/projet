package com.skillquest.jobboard.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import com.skillquest.jobboard.client.GeocodingClient.Coordinates;
import com.skillquest.jobboard.config.GeocodingProperties;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Le client est testé contre un faux Nominatim local : aucun appel réel à OpenStreetMap. */
class GeocodingClientTest {

    HttpServer server;
    final AtomicReference<String> lastQuery = new AtomicReference<>();
    final AtomicReference<String> lastUserAgent = new AtomicReference<>();
    volatile int status = 200;
    volatile String body = "[]";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search", exchange -> {
            lastQuery.set(exchange.getRequestURI().getRawQuery());
            lastUserAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    GeocodingClient client(boolean enabled, Duration minInterval) {
        return new GeocodingClient(new GeocodingProperties(enabled, "http://127.0.0.1:" + server.getAddress().getPort(),
                "SkillQuest-Test/1.0", Duration.ofSeconds(1), Duration.ofSeconds(2), minInterval, "tn"));
    }

    @Test
    void readsLatitudeAndLongitudeAndIdentifiesTheApplication() {
        body = "[{\"lat\":\"36.8002068\",\"lon\":\"10.1857757\",\"display_name\":\"Tunis\"}]";

        Coordinates found = client(true, Duration.ZERO).locate("Tunis").orElseThrow();

        assertThat(found.latitude()).isEqualTo(36.8002068);
        assertThat(found.longitude()).isEqualTo(10.1857757);
        assertThat(lastUserAgent.get()).isEqualTo("SkillQuest-Test/1.0");
        assertThat(lastQuery.get()).contains("q=Tunis").contains("limit=1");
        assertThat(lastQuery.get()).contains("countrycodes=tn");
    }

    @Test
    void sendsThePlaceAsASingleEncodedParameter() {
        body = "[]";

        client(true, Duration.ZERO).locate("Sidi Bou Saïd & Tunis");

        assertThat(lastQuery.get()).contains("q=Sidi%20Bou%20Sa%C3%AFd%20%26%20Tunis").doesNotContain("& Tunis");
    }

    @Test
    void anUnknownPlaceGivesNoCoordinates() {
        body = "[]";

        assertThat(client(true, Duration.ZERO).locate("Nulle part")).isEmpty();
    }

    @Test
    void aServiceErrorGivesNoCoordinatesInsteadOfAnException() {
        status = 503;

        assertThat(client(true, Duration.ZERO).locate("Tunis")).isEmpty();
    }

    @Test
    void anUnreachableServiceGivesNoCoordinates() {
        GeocodingClient dead = new GeocodingClient(new GeocodingProperties(true, "http://127.0.0.1:1", "t",
                Duration.ofMillis(300), Duration.ofMillis(300), Duration.ZERO, "tn"));

        assertThat(dead.locate("Tunis")).isEmpty();
    }

    @Test
    void whenDisabledNothingIsSent() {
        lastQuery.set(null);

        assertThat(client(false, Duration.ZERO).locate("Tunis")).isEmpty();
        assertThat(lastQuery.get()).isNull();
    }

    @Test
    void aBlankPlaceIsNotSent() {
        assertThat(client(true, Duration.ZERO).locate("  ")).isEmpty();
        assertThat(client(true, Duration.ZERO).locate(null)).isEmpty();
        assertThat(lastQuery.get()).isNull();
    }

    @Test
    void callsAreSpacedByTheMinimumInterval() {
        body = "[{\"lat\":\"1\",\"lon\":\"2\"}]";
        GeocodingClient client = client(true, Duration.ofMillis(400));

        long start = System.nanoTime();
        client.locate("A");
        client.locate("B");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(elapsedMs).isGreaterThanOrEqualTo(380);
    }

    @Test
    void simultaneousCallsAreSpacedToo() {
        GeocodingClient client = client(true, Duration.ofMillis(200));

        long start = System.nanoTime();
        CompletableFuture.allOf(
                CompletableFuture.runAsync(() -> client.locate("A")),
                CompletableFuture.runAsync(() -> client.locate("B")),
                CompletableFuture.runAsync(() -> client.locate("C"))).join();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(elapsedMs).isGreaterThanOrEqualTo(380);
    }
}
