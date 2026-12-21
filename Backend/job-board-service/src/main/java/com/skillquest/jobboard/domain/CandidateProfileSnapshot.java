package com.skillquest.jobboard.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Dernier profil connu d'un candidat, mis à jour à chaque appel réussi à gamification-service
 * et à chaque {@code BadgeUnlockedEvent}. Sert de secours pour recommander des offres
 * quand gamification-service est injoignable.
 */
@Document(collection = "candidate_profiles")
public class CandidateProfileSnapshot {

    /** Identifiant du candidat (sujet du JWT). */
    @Id
    private String candidateId;

    private int totalXP;

    private List<String> verifiedBadges = new ArrayList<>();

    private List<String> verifiedSkillTags = new ArrayList<>();

    private Instant updatedAt;

    protected CandidateProfileSnapshot() {
    }

    public CandidateProfileSnapshot(String candidateId, int totalXP, List<String> verifiedBadges,
                                    List<String> verifiedSkillTags) {
        this.candidateId = candidateId;
        this.totalXP = totalXP;
        this.verifiedBadges = new ArrayList<>(verifiedBadges);
        this.verifiedSkillTags = new ArrayList<>(verifiedSkillTags);
        this.updatedAt = Instant.now();
    }

    public static CandidateProfileSnapshot from(CandidateMatchingProfile profile) {
        return new CandidateProfileSnapshot(profile.getCandidateId(), profile.getTotalXP(),
                profile.getVerifiedBadges(), new ArrayList<>(profile.getVerifiedSkillTags()));
    }

    public CandidateMatchingProfile toProfile() {
        return new CandidateMatchingProfile(candidateId, totalXP, verifiedBadges, verifiedSkillTags);
    }

    public String getCandidateId() {
        return candidateId;
    }

    public int getTotalXP() {
        return totalXP;
    }

    public List<String> getVerifiedBadges() {
        return verifiedBadges;
    }

    public List<String> getVerifiedSkillTags() {
        return verifiedSkillTags;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
