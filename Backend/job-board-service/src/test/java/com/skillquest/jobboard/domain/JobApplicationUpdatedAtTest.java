package com.skillquest.jobboard.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.skillquest.jobboard.dto.Dtos.MyApplicationResponse;

import org.junit.jupiter.api.Test;

/** Date du dernier changement de statut, vue par le candidat dans « Mes candidatures ». */
class JobApplicationUpdatedAtTest {

    private static JobApplication application() {
        return new JobApplication("job-1", "cand-1", 100, List.of(), 80);
    }

    @Test
    void theLastUpdateIsTheApplicationDateUntilTheStatusChanges() {
        JobApplication application = application();

        assertThat(application.getUpdatedAt()).isEqualTo(application.getAppliedAt());
    }

    @Test
    void aStatusChangeMovesTheLastUpdateForward() throws InterruptedException {
        JobApplication application = application();
        Thread.sleep(5);

        application.updateStatus(ApplicationStatus.INTERVIEW);

        assertThat(application.getUpdatedAt()).isAfter(application.getAppliedAt());
    }

    @Test
    void settingTheSameStatusAgainChangesNothing() throws InterruptedException {
        JobApplication application = application();
        application.updateStatus(ApplicationStatus.INTERVIEW);
        var first = application.getUpdatedAt();
        Thread.sleep(5);

        application.updateStatus(ApplicationStatus.INTERVIEW);

        assertThat(application.getUpdatedAt()).isEqualTo(first);
    }

    @Test
    void theCandidateSeesTheContractWorkModeAndLastUpdate() {
        JobPosting job = new JobPosting("rec-1", "TechScale", "PFE Java", "d", "Tunis", ContractType.PFE,
                List.of("Java"), 0);
        job.setWorkMode(WorkMode.HYBRID);
        JobApplication application = application();
        application.updateStatus(ApplicationStatus.ACCEPTED);

        MyApplicationResponse response = MyApplicationResponse.of(application, job);

        assertThat(response.contractType()).isEqualTo(ContractType.PFE);
        assertThat(response.workMode()).isEqualTo(WorkMode.HYBRID);
        assertThat(response.updatedAt()).isEqualTo(application.getUpdatedAt());
    }
}
