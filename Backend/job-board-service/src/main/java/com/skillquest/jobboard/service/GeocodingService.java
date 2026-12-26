package com.skillquest.jobboard.service;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.skillquest.jobboard.client.GeocodingClient;
import com.skillquest.jobboard.client.GeocodingClient.Coordinates;

import org.springframework.stereotype.Service;

/**
 * Coordonnées du lieu d'une offre. Le lieu est nettoyé (« Paris (Hybride) » devient « Paris »), et les lieux déjà
 * trouvés sont gardés en mémoire : dix offres à Tunis ne font qu'un seul appel au service externe. Un lieu
 * introuvable n'est pas gardé : une panne passagère ne doit pas le rendre introuvable pour toujours.
 */
@Service
public class GeocodingService {

    private static final int MAX_CACHE = 500;

    private final GeocodingClient client;
    private final Map<String, Coordinates> cache = new ConcurrentHashMap<>();

    public GeocodingService(GeocodingClient client) {
        this.client = client;
    }

    public Optional<Coordinates> locate(String location) {
        String place = clean(location);
        if (place.isEmpty()) {
            return Optional.empty();
        }
        Coordinates cached = cache.get(place);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<Coordinates> found = client.locate(place);
        found.ifPresent(c -> {
            if (cache.size() < MAX_CACHE) {
                cache.put(place, c);
            }
        });
        return found;
    }

    /** « Paris (Hybride) » → « paris » : sans parenthèses, espaces en trop ni majuscules. */
    static String clean(String location) {
        if (location == null) {
            return "";
        }
        return location.replaceAll("\\(.*?\\)", " ").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }
}
