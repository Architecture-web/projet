package com.skillquest.jobboard.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.skillquest.jobboard.client.CourseClient.CourseSummary;
import com.skillquest.jobboard.config.CourseServiceProperties;
import com.skillquest.jobboard.exception.CourseServiceUnavailableException;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Appel REST vers course-service, contre un petit serveur HTTP local qui respecte le contrat d'API. */
class CourseClientTest {

    private HttpServer server;
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{}";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/courses", exchange -> {
            lastQuery.set(exchange.getRequestURI().getRawQuery());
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

    private CourseClient client() {
        return new CourseClient(new CourseServiceProperties("http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(1), Duration.ofSeconds(1), 5, 3));
    }

    @Test
    void readsTheCoursesOfTheContractAndIgnoresUnknownFields() {
        body = """
                {"content":[{"id":"crs_java_adv_01","title":"Java & Architecture Distribuée","slug":"java-architecture-distribuee",
                 "difficulty":"INTERMEDIATE","modulesCount":6,"totalDurationMinutes":360,
                 "tags":["Java","Spring Boot"],"champInconnu":true}],"totalPages":3,"totalElements":28}
                """;

        List<CourseSummary> courses = client().findByTag("Java", 3);

        assertThat(courses).hasSize(1);
        CourseSummary course = courses.get(0);
        assertThat(course.id()).isEqualTo("crs_java_adv_01");
        assertThat(course.title()).isEqualTo("Java & Architecture Distribuée");
        assertThat(course.difficulty()).isEqualTo("INTERMEDIATE");
        assertThat(course.modulesCount()).isEqualTo(6);
        assertThat(course.totalDurationMinutes()).isEqualTo(360);
        assertThat(course.tags()).containsExactly("Java", "Spring Boot");
    }

    @Test
    void sendsTheSkillAsTagAndTheLimitAsSize() {
        body = "{\"content\":[],\"totalPages\":0,\"totalElements\":0}";

        client().findByTag("Spring Boot", 3);

        assertThat(lastQuery.get()).contains("tag=Spring%20Boot").contains("size=3");
    }

    @Test
    void aSkillWithSpecialCharactersIsEncodedAndNotInterpreted() {
        body = "{\"content\":[]}";

        client().findByTag("C++ & C#", 2);

        assertThat(lastQuery.get()).isEqualTo("tag=C%2B%2B%20%26%20C%23&size=2");
    }

    @Test
    void anEmptyOrMissingContentGivesNoCourse() {
        body = "{}";
        assertThat(client().findByTag("Java", 3)).isEmpty();
        body = "null";
        assertThat(client().findByTag("Java", 3)).isEmpty();
    }

    @Test
    void neverReturnsMoreCoursesThanAsked() {
        body = """
                {"content":[{"id":"1","title":"a"},{"id":"2","title":"b"},{"id":"3","title":"c"}]}
                """;

        assertThat(client().findByTag("Java", 2)).hasSize(2);
    }

    @Test
    void aServerErrorIsReportedAsUnavailable() {
        status = 500;

        assertThatThrownBy(() -> client().findByTag("Java", 3)).isInstanceOf(CourseServiceUnavailableException.class);
    }

    @Test
    void anUnreachableServiceIsReportedAsUnavailable() {
        server.stop(0);

        assertThatThrownBy(() -> client().findByTag("Java", 3)).isInstanceOf(CourseServiceUnavailableException.class);
    }
}
