package com.skillquest.jobboard.client;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.skillquest.jobboard.config.GeocodingProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Communication synchrone REST vers Nominatim (OpenStreetMap) : {@code GET /search?q=...&format=jsonv2&limit=1}.
 * Seul le texte du lieu de l'offre est envoyé. Les appels sont espacés d'au moins {@code minInterval}
 * (règle d'usage du service). Une panne ou un lieu introuvable donne un résultat vide, jamais une erreur.
 */
@Component
public class GeocodingClient {

    private static final Logger log = LoggerFactory.getLogger(GeocodingClient.class);

    private final RestClient restClient;
    private final GeocodingProperties props;
    private long nextCallAt = 0;

    public GeocodingClient(GeocodingProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.connectTimeout().toMillis());
        factory.setReadTimeout((int) props.readTimeout().toMillis());
        this.restClient = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(factory)
                .defaultHeader("User-Agent", props.userAgent()).build();
    }

    /** Coordonnées du lieu, ou vide s'il est introuvable ou si le service ne répond pas. */
    public Optional<Coordinates> locate(String place) {
        if (!props.enabled() || place == null || place.isBlank()) {
            return Optional.empty();
        }
        awaitTurn();
        try {
            log.info("[REST Synchrone] GET /search?q={} vers Nominatim (OpenStreetMap)", place);
            String countries = props.countryCodes() == null ? "" : props.countryCodes().trim();
            List<Place> found = restClient.get()
                    .uri("/search?q={q}&format=jsonv2&limit=1&countrycodes={cc}", place, countries)
                    .retrieve()
                    .body(new org.springframework.core.ParameterizedTypeReference<List<Place>>() { });
            if (found == null || found.isEmpty()) {
                return Optional.empty();
            }
            Place first = found.get(0);
            return Optional.of(new Coordinates(Double.parseDouble(first.lat()), Double.parseDouble(first.lon())));
        } catch (RestClientException | NumberFormatException ex) {
            log.warn("[REST Synchrone] géocodage impossible pour « {} » : {}", place, ex.getMessage());
            return Optional.empty();
        }
    }

    /** Attend son tour : les requêtes sont espacées de {@code minInterval} (Nominatim : une requête par seconde au maximum). */
    private void awaitTurn() {
        long wait = reserveTurn();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Réserve le prochain créneau et renvoie l'attente en ms. Le verrou n'est pas gardé pendant l'attente. */
    private synchronized long reserveTurn() {
        long now = System.currentTimeMillis();
        long turn = Math.max(now, nextCallAt);
        nextCallAt = turn + props.minInterval().toMillis();
        return turn - now;
    }

    public record Coordinates(double latitude, double longitude) {
    }

    /** Réponse de Nominatim : latitude et longitude arrivent sous forme de texte. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Place(String lat, String lon) {
    }
}
