package com.skillquest.course.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * UserProgress du blueprint : l'inscription d'un apprenant a un cours et son avancement.
 * Une seule inscription par (apprenant, cours) : index unique.
 */
@Document(collection = "user_progress")
@CompoundIndex(name = "user_course_unique", def = "{'userId': 1, 'courseId': 1}", unique = true)
public class UserProgress {

    @Id
    private String id;

    private String userId;
    private String courseId;
    private Instant enrolledAt;
    private Instant lastActivityAt;
    private Instant completedAt;      // null tant que le cours n'est pas termine
    private List<String> completedLessonIds = new ArrayList<>();

    public UserProgress() {
    }

    public UserProgress(String userId, String courseId) {
        this.userId = userId;
        this.courseId = courseId;
        this.enrolledAt = Instant.now();
        this.lastActivityAt = this.enrolledAt;
    }

    public boolean hasCompleted(String lessonId) {
        return completedLessonIds.contains(lessonId);
    }

    /** Marque une lecon terminee (sans doublon). */
    public void complete(String lessonId) {
        if (!hasCompleted(lessonId)) {
            completedLessonIds.add(lessonId);
        }
        lastActivityAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getCourseId() { return courseId; }
    public void setCourseId(String courseId) { this.courseId = courseId; }

    public Instant getEnrolledAt() { return enrolledAt; }
    public void setEnrolledAt(Instant enrolledAt) { this.enrolledAt = enrolledAt; }

    public Instant getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(Instant lastActivityAt) { this.lastActivityAt = lastActivityAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    public List<String> getCompletedLessonIds() { return completedLessonIds; }
    public void setCompletedLessonIds(List<String> completedLessonIds) { this.completedLessonIds = completedLessonIds; }
}
