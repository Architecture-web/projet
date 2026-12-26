package com.skillquest.jobboard.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.skillquest.jobboard.config.CourseServiceProperties;
import com.skillquest.jobboard.exception.CourseServiceUnavailableException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Communication synchrone REST vers course-service (Course Content) : pour une compétence manquante, demande
 * les cours qui portent ce tag. Route du contrat d'API : {@code GET /api/courses?tag=...&size=...}, réponse
 * paginée {@code {content: [...], totalPages, totalElements}}.
 */
@Component
public class CourseClient {

    private static final Logger log = LoggerFactory.getLogger(CourseClient.class);

    private final RestClient restClient;

    public CourseClient(CourseServiceProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.connectTimeout().toMillis());
        factory.setReadTimeout((int) props.readTimeout().toMillis());
        this.restClient = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(factory).build();
    }

    /**
     * Cours qui enseignent une compétence ({@code GET /api/courses?tag={skill}&size={limit}}).
     *
     * @throws CourseServiceUnavailableException si course-service est injoignable ou répond en erreur
     */
    public List<CourseSummary> findByTag(String skill, int limit) {
        try {
            log.info("[REST Synchrone] GET /api/courses?tag={} vers course-service", skill);
            CoursePage page = restClient.get()
                    // Variables de gabarit : la valeur est encodée en entier (« C++ & C# » reste un seul paramètre)
                    .uri("/api/courses?tag={tag}&size={size}", skill, limit)
                    .retrieve()
                    .body(CoursePage.class);
            if (page == null || page.content() == null) {
                return List.of();
            }
            return page.content().stream().limit(limit).toList();
        } catch (RestClientException ex) {
            log.warn("[REST Synchrone] course-service indisponible : {}", ex.getMessage());
            throw new CourseServiceUnavailableException("course-service est injoignable", ex);
        }
    }

    /** Page de cours renvoyée par course-service (seuls les champs utiles sont lus). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CoursePage(List<CourseSummary> content, int totalPages, long totalElements) {
    }

    /** Résumé d'un cours du catalogue. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CourseSummary(String id, String title, String slug, String difficulty, Integer modulesCount,
                                Integer totalDurationMinutes, List<String> tags) {
    }
}
