package com.skillquest.gamification.domain;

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
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

/**
 * Parcours métier (ex. « Développeur Backend »). Un même métier existe en niveau débutant et en niveau avancé.
 * {@code courseIds} référence les cours (course-service) qui composent le parcours.
 */
@Entity
@Table(name = "metier")
public class Metier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MetierLevel level;

    @Column(name = "required_xp", nullable = false)
    private int requiredXP;

    @ElementCollection
    @CollectionTable(name = "metier_course", joinColumns = @JoinColumn(name = "metier_id"))
    @OrderColumn(name = "position")
    @Column(name = "course_id", nullable = false, length = 100)
    private List<String> courseIds = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Metier() {
    }

    public Metier(String title, String description, MetierLevel level, int requiredXP, List<String> courseIds) {
        update(title, description, level, requiredXP, courseIds);
    }

    public void update(String title, String description, MetierLevel level, int requiredXP, List<String> courseIds) {
        this.title = title;
        this.description = description;
        this.level = level;
        this.requiredXP = requiredXP;
        this.courseIds.clear();
        this.courseIds.addAll(courseIds);
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public MetierLevel getLevel() {
        return level;
    }

    public int getRequiredXP() {
        return requiredXP;
    }

    public List<String> getCourseIds() {
        return courseIds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
