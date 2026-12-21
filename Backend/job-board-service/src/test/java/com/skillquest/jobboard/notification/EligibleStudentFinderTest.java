package com.skillquest.jobboard.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.client.GamificationClient;
import com.skillquest.jobboard.client.GamificationClient.LeaderboardEntry;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.service.ProfileService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EligibleStudentFinderTest {

    @Mock GamificationClient gamification;
    @Mock ProfileService profiles;
    @Mock AuthClient auth;

    private EligibleStudentFinder finder(int maxRecipients) {
        JobBoardProperties props = new JobBoardProperties(
                new JobBoardProperties.Gamification("http://x", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Security("secret"),
                new JobBoardProperties.Cors(List.of()),
                new JobBoardProperties.Messaging("e", "a", "b", "m", "q", "k"),
                new JobBoardProperties.Search(100, 500),
                new JobBoardProperties.Auth("http://y", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Notifications(true, maxRecipients, 50));
        return new EligibleStudentFinder(gamification, profiles, auth, props);
    }

    private static JobPosting job(List<String> skills, int minimumXP) {
        JobPosting job = new JobPosting("rec-1", "TechScale", "Dev Backend", "d", "Paris", ContractType.CDI, skills, minimumXP);
        job.setId("job-1");
        return job;
    }

    private static LeaderboardEntry entry(String userId, int xp) {
        return new LeaderboardEntry(1, userId, xp, 1);
    }

    private void profile(String userId, int xp, String... tags) {
        when(profiles.fetchLive(userId)).thenReturn(new CandidateMatchingProfile(userId, xp, List.of(), List.of(tags)));
    }

    private void user(String userId, String email, boolean active, String role) {
        when(auth.getUser(userId)).thenReturn(Optional.of(new UserSummary(userId, "Nom " + userId, email, Set.of(role), active)));
    }

    @Test
    void onlyStudentsWhoMeetEveryRecruitmentRuleAreSelected() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(
                entry("ok", 600), entry("low-xp", 50), entry("no-skill", 300), entry("inactive", 300),
                entry("recruiter", 300), entry("no-email", 300), entry("unknown", 300), entry("broken", 300)));
        profile("ok", 600, "java");
        profile("no-skill", 300, "python");
        profile("inactive", 300, "java");
        profile("recruiter", 300, "java");
        profile("no-email", 300, "java");
        profile("unknown", 300, "java");
        when(profiles.fetchLive("broken")).thenThrow(new GamificationUnavailableException("down", null));
        user("ok", "ok@example.com", true, "ROLE_STUDENT");
        user("inactive", "inactive@example.com", false, "ROLE_STUDENT");
        user("recruiter", "recruiter@example.com", true, "ROLE_RECRUITER");
        user("no-email", " ", true, "ROLE_STUDENT");
        when(auth.getUser("unknown")).thenReturn(Optional.empty());

        List<EligibleStudent> eligible = finder(200).findFor(job(List.of("Java", "Spring Boot"), 100));

        assertThat(eligible).hasSize(1);
        EligibleStudent student = eligible.get(0);
        assertThat(student.userId()).isEqualTo("ok");
        assertThat(student.email()).isEqualTo("ok@example.com");
        assertThat(student.fullName()).isEqualTo("Nom ok");
        assertThat(student.matchedSkills()).isEqualTo(1);
        assertThat(student.matchingScore()).isEqualTo(65);   // 70 % * 1/2 + 30 % * 1
        verify(profiles, never()).fetchLive("low-xp");       // éliminé sur l'XP avant tout appel
    }

    @Test
    void aJobWithoutRequiredSkillsOnlyChecksTheXp() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("a", 500), entry("b", 200), entry("c", 20)));
        profile("a", 500, "java");
        profile("b", 200, "python");
        user("a", "a@example.com", true, "ROLE_STUDENT");
        user("b", "b@example.com", true, "ROLE_STUDENT");

        List<EligibleStudent> eligible = finder(200).findFor(job(List.of(), 100));

        assertThat(eligible).extracting(EligibleStudent::userId).containsExactly("a", "b");
        assertThat(eligible).extracting(EligibleStudent::matchingScore).containsExactly(100, 100);
    }

    @Test
    void theXpOfTheLiveProfileDecidesNotTheOneOfTheLeaderboard() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("a", 500)));
        profile("a", 50, "java");   // le profil certifié dit 50 XP : en dessous du minimum de 100

        assertThat(finder(200).findFor(job(List.of("Java"), 100))).isEmpty();
        verify(auth, never()).getUser(anyString());
    }

    @Test
    void nobodyIsNotifiedWhenGamificationIsDown() {
        when(gamification.getLeaderboard(anyInt())).thenThrow(new GamificationUnavailableException("down", null));

        assertThat(finder(200).findFor(job(List.of("Java"), 0))).isEmpty();
        verify(profiles, never()).fetchLive(anyString());
    }

    @Test
    void theNumberOfRecipientsIsCapped() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("a", 500), entry("b", 400), entry("c", 300), entry("d", 200)));
        for (String id : List.of("a", "b")) {
            profile(id, 500, "java");
            user(id, id + "@example.com", true, "ROLE_STUDENT");
        }

        List<EligibleStudent> eligible = finder(2).findFor(job(List.of("Java"), 0));

        assertThat(eligible).extracting(EligibleStudent::userId).containsExactly("a", "b");
        verify(profiles, never()).fetchLive("c");   // on s'arrête dès que le maximum est atteint
    }

    @Test
    void aStudentWithoutAFullNameFallsBackToTheEmail() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("a", 500)));
        profile("a", 500, "java");
        when(auth.getUser("a")).thenReturn(Optional.of(new UserSummary("a", null, "a@example.com", Set.of("ROLE_STUDENT"), true)));

        assertThat(finder(200).findFor(job(List.of("Java"), 0))).extracting(EligibleStudent::fullName).containsExactly("a@example.com");
    }
}
