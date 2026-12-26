package com.skillquest.jobboard.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.skillquest.jobboard.dto.Dtos.JobResponse;

import org.junit.jupiter.api.Test;

class JobPostingCoordinatesTest {

    JobPosting tunisJob() {
        JobPosting job = new JobPosting("rec-1", "ACME", "Dev", "desc", "Tunis", ContractType.CDI, List.of("Java"), 0);
        job.setCoordinates(36.8, 10.18);
        return job;
    }

    void edit(JobPosting job, String location) {
        job.update("ACME", "Dev", "desc", location, ContractType.CDI, List.of("Java"), 0);
    }

    @Test
    void anOfferHasNoPositionUntilItIsGeocoded() {
        JobPosting job = new JobPosting("rec-1", "ACME", "Dev", "desc", "Tunis", ContractType.CDI, List.of("Java"), 0);

        assertThat(job.getLatitude()).isNull();
        assertThat(JobResponse.from(job).latitude()).isNull();
    }

    @Test
    void thePositionIsExposedInTheResponse() {
        JobResponse response = JobResponse.from(tunisJob());

        assertThat(response.latitude()).isEqualTo(36.8);
        assertThat(response.longitude()).isEqualTo(10.18);
    }

    @Test
    void changingThePlaceForgetsThePosition() {
        JobPosting job = tunisJob();

        edit(job, "Sousse");

        assertThat(job.getLatitude()).isNull();
        assertThat(job.getLongitude()).isNull();
    }

    @Test
    void editingWithoutChangingThePlaceKeepsThePosition() {
        JobPosting job = tunisJob();

        edit(job, "tunis");

        assertThat(job.getLatitude()).isEqualTo(36.8);
    }
}
