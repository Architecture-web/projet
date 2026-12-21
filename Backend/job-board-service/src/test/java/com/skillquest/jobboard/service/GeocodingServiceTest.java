package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.skillquest.jobboard.client.GeocodingClient;
import com.skillquest.jobboard.client.GeocodingClient.Coordinates;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GeocodingServiceTest {

    @Mock GeocodingClient client;

    @Test
    void cleansThePlaceBeforeSearching() {
        assertThat(GeocodingService.clean("  Paris (Hybride) ")).isEqualTo("paris");
        assertThat(GeocodingService.clean("Tunis  Centre")).isEqualTo("tunis centre");
        assertThat(GeocodingService.clean("(Télétravail)")).isEmpty();
        assertThat(GeocodingService.clean(null)).isEmpty();
    }

    @Test
    void aKnownPlaceIsOnlyLookedUpOnce() {
        when(client.locate("tunis")).thenReturn(Optional.of(new Coordinates(36.8, 10.18)));
        GeocodingService service = new GeocodingService(client);

        assertThat(service.locate("Tunis")).isPresent();
        assertThat(service.locate("  TUNIS (Hybride)")).contains(new Coordinates(36.8, 10.18));

        verify(client, times(1)).locate("tunis");
    }

    @Test
    void anUnknownPlaceIsRetriedNextTime() {
        when(client.locate("nulle part")).thenReturn(Optional.empty());
        GeocodingService service = new GeocodingService(client);

        assertThat(service.locate("Nulle part")).isEmpty();
        assertThat(service.locate("Nulle part")).isEmpty();

        verify(client, times(2)).locate("nulle part");
    }

    @Test
    void aPlaceWithNothingToSearchIsNotSent() {
        GeocodingService service = new GeocodingService(client);

        assertThat(service.locate("(Télétravail)")).isEmpty();
        assertThat(service.locate(null)).isEmpty();

        verify(client, times(0)).locate("");
    }
}
