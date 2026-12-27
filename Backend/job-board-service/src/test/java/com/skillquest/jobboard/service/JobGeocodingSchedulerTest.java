package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.client.GeocodingClient.Coordinates;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobGeocodingSchedulerTest {

    @Mock JobPostingRepository jobs;
    @Mock GeocodingService geocoding;

    JobPosting job(String location) {
        return new JobPosting("rec-1", "ACME", "Dev", "desc", location, ContractType.CDI, List.of("Java"), 0);
    }

    @Test
    void placesTheOffersThatHaveNoPositionYet() {
        JobPosting tunis = job("Tunis");
        when(jobs.findByLatitudeIsNull()).thenReturn(List.of(tunis));
        when(geocoding.locate("Tunis")).thenReturn(Optional.of(new Coordinates(36.8, 10.18)));

        int placed = new JobGeocodingScheduler(jobs, geocoding).geocodePending();

        assertThat(placed).isEqualTo(1);
        assertThat(tunis.getLatitude()).isEqualTo(36.8);
        assertThat(tunis.getLongitude()).isEqualTo(10.18);
        verify(jobs).save(tunis);
    }

    @Test
    void anUnfoundPlaceIsLeftAloneAndDoesNotStopTheOthers() {
        JobPosting nowhere = job("Nulle part");
        JobPosting sfax = job("Sfax");
        when(jobs.findByLatitudeIsNull()).thenReturn(List.of(nowhere, sfax));
        when(geocoding.locate("Nulle part")).thenReturn(Optional.empty());
        when(geocoding.locate("Sfax")).thenReturn(Optional.of(new Coordinates(34.7, 10.7)));

        int placed = new JobGeocodingScheduler(jobs, geocoding).geocodePending();

        assertThat(placed).isEqualTo(1);
        assertThat(nowhere.getLatitude()).isNull();
        verify(jobs, never()).save(nowhere);
        verify(jobs).save(sfax);
    }

    @Test
    void handlesAtMostTheMaximumPerRun() {
        List<JobPosting> many = new ArrayList<>();
        for (int i = 0; i < JobGeocodingScheduler.MAX_PER_RUN + 10; i++) {
            many.add(job("Ville " + i));
        }
        when(jobs.findByLatitudeIsNull()).thenReturn(many);
        when(geocoding.locate(any())).thenReturn(Optional.of(new Coordinates(1, 2)));

        int placed = new JobGeocodingScheduler(jobs, geocoding).geocodePending();

        assertThat(placed).isEqualTo(JobGeocodingScheduler.MAX_PER_RUN);
        verify(geocoding, times(JobGeocodingScheduler.MAX_PER_RUN)).locate(any());
    }

    @Test
    void aDatabaseFailureDoesNotEscapeTheScheduledRun() {
        when(jobs.findByLatitudeIsNull()).thenThrow(new IllegalStateException("mongo indisponible"));

        JobGeocodingScheduler scheduler = new JobGeocodingScheduler(jobs, geocoding);

        assertThatCode(scheduler::geocodePendingJobs).doesNotThrowAnyException();
    }
}
