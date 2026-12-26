package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import com.skillquest.jobboard.client.CourseClient;
import com.skillquest.jobboard.client.CourseClient.CourseSummary;
import com.skillquest.jobboard.config.CourseServiceProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.SkillGapResponse;
import com.skillquest.jobboard.exception.CourseServiceUnavailableException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SkillGapServiceTest {

    @Mock JobService jobService;
    @Mock ProfileService profiles;
    @Mock CourseClient courseClient;

    SkillGapService service;

    @BeforeEach
    void setUp() {
        service = new SkillGapService(jobService, profiles, courseClient,
                new CourseServiceProperties("http://localhost:8082", Duration.ofSeconds(1), Duration.ofSeconds(1), 3, 2));
    }

    private static JobPosting job(List<String> skills, int minimumXP) {
        JobPosting job = new JobPosting("rec-1", "TechScale", "Dev Backend", "d", "Paris", ContractType.CDI, skills, minimumXP);
        job.setId("job-1");
        return job;
    }

    private static CandidateMatchingProfile student(int xp, String... tags) {
        return new CandidateMatchingProfile("cand-1", xp, List.of(), List.of(tags));
    }

    private static CourseSummary course(String id, String title) {
        return new CourseSummary(id, title, id, "INTERMEDIATE", 6, 360, List.of("Docker"));
    }

    @Test
    void listsMatchedAndMissingSkillsWithTheCoursesOfEachMissingOne() {
        JobPosting job = job(List.of("Java", "Docker", "Kubernetes"), 1000);
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(profiles.fetchWithFallback("cand-1")).thenReturn(student(800, "Expert Java"));
        when(courseClient.findByTag("Docker", 2)).thenReturn(List.of(course("crs-docker", "Docker pour les devs")));
        when(courseClient.findByTag("Kubernetes", 2)).thenReturn(List.of());

        SkillGapResponse gap = service.analyse("job-1", "cand-1");

        assertThat(gap.jobId()).isEqualTo("job-1");
        assertThat(gap.matchedSkills()).containsExactly("Java");
        assertThat(gap.missingSkills()).extracting(m -> m.skill()).containsExactly("Docker", "Kubernetes");
        assertThat(gap.missingSkills().get(0).courses()).extracting(c -> c.title()).containsExactly("Docker pour les devs");
        assertThat(gap.missingSkills().get(1).courses()).isEmpty();
        assertThat(gap.coursesAvailable()).isTrue();
        assertThat(gap.currentXP()).isEqualTo(800);
        assertThat(gap.requiredXP()).isEqualTo(1000);
        assertThat(gap.meetsMinimumXP()).isFalse();
    }

    @Test
    void aStudentWhoHasEverythingGetsNoMissingSkillAndCourseServiceIsNotCalled() {
        when(jobService.getEntity("job-1")).thenReturn(job(List.of("Java"), 0));
        when(profiles.fetchWithFallback("cand-1")).thenReturn(student(100, "Java"));

        SkillGapResponse gap = service.analyse("job-1", "cand-1");

        assertThat(gap.missingSkills()).isEmpty();
        assertThat(gap.matchingScore()).isEqualTo(100);
        assertThat(gap.meetsMinimumXP()).isTrue();
        verify(courseClient, never()).findByTag(anyString(), anyInt());
    }

    @Test
    void whenCourseServiceIsDownTheGapIsStillReturnedAndOnlyOneCallIsAttempted() {
        when(jobService.getEntity("job-1")).thenReturn(job(List.of("Docker", "Kubernetes", "Terraform"), 0));
        when(profiles.fetchWithFallback("cand-1")).thenReturn(student(0));
        when(courseClient.findByTag(anyString(), anyInt()))
                .thenThrow(new CourseServiceUnavailableException("course-service est injoignable", null));

        SkillGapResponse gap = service.analyse("job-1", "cand-1");

        assertThat(gap.coursesAvailable()).isFalse();
        assertThat(gap.missingSkills()).extracting(m -> m.skill()).containsExactly("Docker", "Kubernetes", "Terraform");
        assertThat(gap.missingSkills()).allSatisfy(m -> assertThat(m.courses()).isEmpty());
        verify(courseClient, times(1)).findByTag(anyString(), anyInt());
    }

    @Test
    void onlyTheFirstMaxSkillsAreLookedUp() {
        when(jobService.getEntity("job-1")).thenReturn(job(List.of("A", "B", "C", "D", "E"), 0));
        when(profiles.fetchWithFallback("cand-1")).thenReturn(student(0));
        when(courseClient.findByTag(anyString(), anyInt())).thenReturn(List.of(course("crs", "Un cours")));

        SkillGapResponse gap = service.analyse("job-1", "cand-1");

        assertThat(gap.missingSkills()).hasSize(5);
        verify(courseClient, times(3)).findByTag(anyString(), anyInt());
        assertThat(gap.missingSkills().get(3).courses()).isEmpty();
        assertThat(gap.coursesAvailable()).isTrue();
    }

    @Test
    void anOfferNotYetAcceptedIsNotFound() {
        JobPosting pending = job(List.of("Java"), 0);
        pending.submitForReview();
        when(jobService.getEntity("job-1")).thenReturn(pending);

        assertThatThrownBy(() -> service.analyse("job-1", "cand-1")).isInstanceOf(ResourceNotFoundException.class);
        verify(profiles, never()).fetchWithFallback(anyString());
    }

    @Test
    void gamificationBeingDownWithoutSnapshotIsReportedAsUnavailable() {
        when(jobService.getEntity("job-1")).thenReturn(job(List.of("Java"), 0));
        when(profiles.fetchWithFallback("cand-1")).thenThrow(new GamificationUnavailableException("down", null));

        assertThatThrownBy(() -> service.analyse("job-1", "cand-1")).isInstanceOf(GamificationUnavailableException.class);
    }
}
