package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class JobExpirationSchedulerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneId.of("UTC"));

    @Test
    void closesOffersAccordingToTodayOfTheClock() {
        JobService jobService = mock(JobService.class);
        when(jobService.closeExpiredJobs(LocalDate.of(2026, 12, 21))).thenReturn(3);

        new JobExpirationScheduler(jobService, CLOCK).closeExpiredJobs();

        verify(jobService).closeExpiredJobs(LocalDate.of(2026, 12, 21));
    }

    @Test
    void aFailureDoesNotStopTheScheduler() {
        JobService jobService = mock(JobService.class);
        when(jobService.closeExpiredJobs(LocalDate.of(2026, 12, 21))).thenThrow(new IllegalStateException("MongoDB down"));

        assertThatCode(() -> new JobExpirationScheduler(jobService, CLOCK).closeExpiredJobs()).doesNotThrowAnyException();
    }
}
