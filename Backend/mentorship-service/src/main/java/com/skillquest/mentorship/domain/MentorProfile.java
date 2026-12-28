package com.skillquest.mentorship.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "mentor_profiles")
public class MentorProfile {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true, length = 128)
    private String userId;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "avatar_url", length = 512)
    private String avatarUrl;

    @Column(nullable = false, length = 2000)
    private String bio;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mentor_specialties", joinColumns = @JoinColumn(name = "mentor_profile_id"))
    @Column(name = "specialty", length = 80)
    private List<String> specialties = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private MentorStatus status;

    @Column(name = "community_reputation_score", nullable = false)
    private int communityReputationScore;

    @Column(name = "accepted_solutions_count", nullable = false)
    private int acceptedSolutionsCount;

    @Column(name = "average_rating", nullable = false)
    private double averageRating;

    @Column(name = "ratings_count", nullable = false)
    private int ratingsCount;

    @Column(name = "completed_sessions_count", nullable = false)
    private int completedSessionsCount;

    @Column(nullable = false)
    private boolean available;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MentorProfile() {
    }

    public MentorProfile(
            String userId,
            String displayName,
            String avatarUrl,
            String bio,
            List<String> specialties,
            MentorStatus status,
            int communityReputationScore,
            int acceptedSolutionsCount) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.displayName = displayName;
        this.avatarUrl = avatarUrl;
        this.bio = bio;
        this.specialties = specialties == null ? new ArrayList<>() : new ArrayList<>(specialties);
        this.status = status;
        this.communityReputationScore = communityReputationScore;
        this.acceptedSolutionsCount = acceptedSolutionsCount;
        this.averageRating = 0.0;
        this.ratingsCount = 0;
        this.completedSessionsCount = 0;
        this.available = status == MentorStatus.VERIFIED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void verify() {
        this.status = MentorStatus.VERIFIED;
        this.available = true;
        this.updatedAt = Instant.now();
    }

    public void suspend() {
        this.status = MentorStatus.SUSPENDED;
        this.available = false;
        this.updatedAt = Instant.now();
    }

    public void addCommunityReputation(int deltaPoints, boolean acceptedSolution) {
        this.communityReputationScore = Math.max(0, this.communityReputationScore + deltaPoints);
        if (acceptedSolution) {
            this.acceptedSolutionsCount++;
        }
        this.updatedAt = Instant.now();
    }

    public void recordCompletedSession(Integer rating) {
        this.completedSessionsCount++;
        if (rating != null && rating >= 1 && rating <= 5) {
            double total = this.averageRating * this.ratingsCount + rating;
            this.ratingsCount++;
            this.averageRating = Math.round((total / this.ratingsCount) * 100.0) / 100.0;
        }
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public List<String> getSpecialties() { return specialties; }
    public void setSpecialties(List<String> specialties) {
        this.specialties = specialties == null ? new ArrayList<>() : new ArrayList<>(specialties);
    }
    public MentorStatus getStatus() { return status; }
    public int getCommunityReputationScore() { return communityReputationScore; }
    public int getAcceptedSolutionsCount() { return acceptedSolutionsCount; }
    public double getAverageRating() { return averageRating; }
    public int getRatingsCount() { return ratingsCount; }
    public int getCompletedSessionsCount() { return completedSessionsCount; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; this.updatedAt = Instant.now(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
