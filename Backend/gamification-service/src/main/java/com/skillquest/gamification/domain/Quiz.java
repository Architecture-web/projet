package com.skillquest.gamification.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Un quiz (mini-jeu) rattaché à un cours. {@code xpReward} est l'XP maximale gagnée avec 100 % de bonnes réponses. */
@Entity
@Table(name = "quiz", indexes = @Index(name = "idx_quiz_course", columnList = "course_id"))
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private String courseId;

    @Column(nullable = false)
    private String title;

    @Column(length = 500)
    private String description;

    @Column(name = "xp_reward", nullable = false)
    private int xpReward = 20;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Module du cours auquel le quiz est rattaché (optionnel : null = quiz du cours entier). */
    @Column(name = "module_id")
    private String moduleId;

    /** Fenêtre de passage : tous les étudiants passent le quiz en même temps. Null = toujours ouvert. */
    @Column(name = "opens_at")
    private Instant opensAt;

    @Column(name = "closes_at")
    private Instant closesAt;

    /** Date d'envoi du rappel « il reste un jour » ; null tant que le rappel n'est pas parti. */
    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<QuizQuestion> questions = new ArrayList<>();

    protected Quiz() {
    }

    public Quiz(String courseId, String title, String description, int xpReward) {
        update(courseId, title, description, xpReward);
    }

    public void update(String courseId, String title, String description, int xpReward) {
        this.courseId = courseId;
        this.title = title;
        this.description = description;
        this.xpReward = xpReward;
    }

    /** Définit la fenêtre d'ouverture. Changer la date d'ouverture réarme le rappel. */
    public void schedule(Instant opensAt, Instant closesAt) {
        if (!Objects.equals(this.opensAt, opensAt)) {
            this.reminderSentAt = null;
        }
        this.opensAt = opensAt;
        this.closesAt = closesAt;
    }

    /** Vrai si le quiz peut être joué à l'instant {@code now}. */
    public boolean isOpenAt(Instant now) {
        return (opensAt == null || !now.isBefore(opensAt)) && (closesAt == null || now.isBefore(closesAt));
    }

    public boolean isBeforeOpeningAt(Instant now) {
        return opensAt != null && now.isBefore(opensAt);
    }

    public void markReminderSent(Instant when) {
        this.reminderSentAt = when;
    }

    /** Remplace toutes les questions (les anciennes sont supprimées grâce à orphanRemoval). */
    public void replaceQuestions(List<QuizQuestion> newQuestions) {
        questions.clear();
        int position = 0;
        for (QuizQuestion question : newQuestions) {
            question.attachTo(this, position++);
            questions.add(question);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getModuleId() {
        return moduleId;
    }

    public void attachToModule(String moduleId) {
        this.moduleId = moduleId;
    }

    public String getCourseId() {
        return courseId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getXpReward() {
        return xpReward;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getOpensAt() {
        return opensAt;
    }

    public Instant getClosesAt() {
        return closesAt;
    }

    public Instant getReminderSentAt() {
        return reminderSentAt;
    }

    public List<QuizQuestion> getQuestions() {
        return questions;
    }
}
