package com.skillquest.jobboard.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class JobPostingDeadlineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

    private static JobPosting job() {
        return new JobPosting("rec-1", "TechScale", "Dev Backend", "Description", "Paris",
                ContractType.CDI, List.of("Java"), 0);
    }

    @Test
    void anOfferWithoutDeadlineNeverExpires() {
        JobPosting job = job();

        assertThat(job.getApplicationDeadline()).isNull();
        assertThat(job.isExpired(TODAY.plusYears(10))).isFalse();
        assertThat(job.acceptsApplications(TODAY.plusYears(10))).isTrue();
    }

    @Test
    void theDeadlineDayItselfStillAcceptsApplications() {
        JobPosting job = job();
        job.setApplicationDeadline(TODAY);

        assertThat(job.isExpired(TODAY)).isFalse();
        assertThat(job.acceptsApplications(TODAY)).isTrue();
    }

    @Test
    void theDayAfterTheDeadlineTheOfferIsExpired() {
        JobPosting job = job();
        job.setApplicationDeadline(TODAY);

        assertThat(job.isExpired(TODAY.plusDays(1))).isTrue();
        assertThat(job.acceptsApplications(TODAY.plusDays(1))).isFalse();
    }

    @Test
    void aClosedOrUnpublishedOfferDoesNotAcceptApplicationsEvenBeforeTheDeadline() {
        JobPosting closed = job();
        closed.setApplicationDeadline(TODAY.plusDays(5));
        closed.closeJob();
        JobPosting pending = job();
        pending.setApplicationDeadline(TODAY.plusDays(5));
        pending.submitForReview();

        assertThat(closed.acceptsApplications(TODAY)).isFalse();
        assertThat(pending.acceptsApplications(TODAY)).isFalse();
    }

    @Test
    void updateReplacesTheDeadlineAndTheOverloadWithoutDeadlineKeepsIt() {
        JobPosting job = job();
        job.setApplicationDeadline(TODAY);

        job.update("TechScale", "Dev Backend 2", "d", "Tunis", ContractType.CDD, List.of("Java"), 0, TODAY.plusDays(30));
        assertThat(job.getApplicationDeadline()).isEqualTo(TODAY.plusDays(30));

        job.update("TechScale", "Dev Backend 3", "d", "Tunis", ContractType.CDD, List.of("Java"), 0);
        assertThat(job.getApplicationDeadline()).isEqualTo(TODAY.plusDays(30));

        job.update("TechScale", "Dev Backend 4", "d", "Tunis", ContractType.CDD, List.of("Java"), 0, null);
        assertThat(job.getApplicationDeadline()).isNull();
    }
}
