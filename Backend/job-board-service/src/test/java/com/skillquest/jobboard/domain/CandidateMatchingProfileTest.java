package com.skillquest.jobboard.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class CandidateMatchingProfileTest {

    private static JobPosting job(List<String> skills, int minimumXP) {
        return new JobPosting("recruiter-1", "TechScale", "Dev Backend", "Description", "Paris",
                ContractType.CDI, skills, minimumXP);
    }

    @Test
    void perfectMatchScores100() {
        var profile = new CandidateMatchingProfile("c1", 2000, List.of("Expert Spring Boot"),
                List.of("spring_pro", "Expert Spring Boot", "Java Avancé"));

        assertThat(profile.calculateMatch(job(List.of("Java", "Spring Boot"), 1500))).isEqualTo(100);
    }

    @Test
    void halfOfTheSkillsAndEnoughXpScoresSixtyFive() {
        var profile = new CandidateMatchingProfile("c1", 1500, List.of(), List.of("Java Avancé"));

        // 70 % * 1/2 + 30 % * 1 = 65
        assertThat(profile.calculateMatch(job(List.of("Java", "RabbitMQ"), 1500))).isEqualTo(65);
    }

    @Test
    void xpBelowMinimumLowersTheXpPartProportionally() {
        var profile = new CandidateMatchingProfile("c1", 500, List.of(), List.of("Java"));

        // 70 % * 1 + 30 % * (500 / 1000) = 85
        assertThat(profile.calculateMatch(job(List.of("Java"), 1000))).isEqualTo(85);
    }

    @Test
    void noVerifiedSkillMatchesNothing() {
        var profile = CandidateMatchingProfile.empty("c1");

        assertThat(profile.countMatchedSkills(job(List.of("Java"), 0))).isZero();
        assertThat(profile.calculateMatch(job(List.of("Java"), 0))).isEqualTo(30);
    }

    @Test
    void jobWithoutRequirementsIsAlwaysAPerfectMatch() {
        assertThat(CandidateMatchingProfile.empty("c1").calculateMatch(job(List.of(), 0))).isEqualTo(100);
    }

    @Test
    void skillMatchingIsCaseInsensitiveAndWholeWord() {
        var profile = new CandidateMatchingProfile("c1", 0, List.of(), List.of("JavaScript Expert"));

        assertThat(profile.countMatchedSkills(job(List.of("java"), 0))).isZero();
        assertThat(profile.countMatchedSkills(job(List.of("JAVASCRIPT"), 0))).isEqualTo(1);
    }

    @Test
    void minimumXpCheck() {
        var profile = new CandidateMatchingProfile("c1", 1000, List.of(), List.of());

        assertThat(profile.meetsMinimumXP(job(List.of(), 1000))).isTrue();
        assertThat(profile.meetsMinimumXP(job(List.of(), 1001))).isFalse();
    }
}
