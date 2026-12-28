package com.skillquest.course.domain;

/**
 * Lecon : stockee DANS le module (document imbrique MongoDB), pas dans une collection a part.
 */
public class Lesson {

    private String lessonId;
    private String title;
    private LessonType type;
    private String contentMarkdown;
    private String videoUrl;
    private Integer durationMinutes;
    private String exerciseRefId;   // reference vers l'exercice du Code Execution Service
    private Integer points;         // EXERCISE : points gagnes quand tous les tests passent
    private Integer maxAttempts;    // EXERCISE : nombre maximum de soumissions (null = illimite)

    public Lesson() {
    }

    public String getLessonId() { return lessonId; }
    public void setLessonId(String lessonId) { this.lessonId = lessonId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public LessonType getType() { return type; }
    public void setType(LessonType type) { this.type = type; }

    public String getContentMarkdown() { return contentMarkdown; }
    public void setContentMarkdown(String contentMarkdown) { this.contentMarkdown = contentMarkdown; }

    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public String getExerciseRefId() { return exerciseRefId; }
    public void setExerciseRefId(String exerciseRefId) { this.exerciseRefId = exerciseRefId; }

    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }

    public Integer getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(Integer maxAttempts) { this.maxAttempts = maxAttempts; }
}
