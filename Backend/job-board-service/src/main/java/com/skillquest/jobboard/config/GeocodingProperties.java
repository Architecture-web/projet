package com.skillquest.jobboard.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Service de géocodage externe (Nominatim / OpenStreetMap, sans clé API) : transforme le lieu d'une offre
 * (« Tunis », « Paris (Hybride) ») en coordonnées pour l'afficher sur une carte. {@code minInterval} respecte la
 * règle d'usage de Nominatim (une requête par seconde au plus) ; {@code userAgent} identifie l'application, comme
 * l'exige ce service. {@code countryCodes} (« tn », « tn,fr »…) limite la recherche à ces pays, sinon « lac » ou
 * « kram » seraient placés n'importe où dans le monde (vide = monde entier). {@code enabled=false} coupe les appels : les offres n'ont alors pas de coordonnées.
 */
@ConfigurationProperties(prefix = "jobboard.geocoding")
public record GeocodingProperties(boolean enabled, String baseUrl, String userAgent,
                                  Duration connectTimeout, Duration readTimeout, Duration minInterval,
                                  String countryCodes) {
}
