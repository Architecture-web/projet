package com.skillquest.course.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Document MongoDB de la collection "courses".
 * Un cours contient ses modules, qui contiennent leurs lecons :
 * tout le plan du cours est lu en une seule requete (GET /api/courses/{id}).
 */
@Document(collection = "courses")
public class Course {

    @Id
    private String id;

    private String title;

    @Indexed(unique = true)
    private String slug;

    private String description;
    private DifficultyLevel difficulty;
    private String instructorId;      // id de l'utilisateur dans Auth & Identity Service
    private Boolean isPublished = false;
    private Instant createdAt;

    private List<CourseModule> modules = new ArrayList<>();

    public Course() {
    }

    /** +addModule(module) du diagramme : ajoute puis garde les modules tries par orderIndex. */
    public void addModule(CourseModule module) {
        modules.add(module);
        sortModules();
    }

    public void sortModules() {
        modules.sort(Comparator.comparing(CourseModule::getOrderIndex));
    }

    public Optional<CourseModule> findModule(String moduleId) {
        return modules.stream().filter(m -> m.getModuleId().equals(moduleId)).findFirst();
    }

    public boolean removeModule(String moduleId) {
        return modules.removeIf(m -> m.getModuleId().equals(moduleId));
    }

    /** Un cours est publiable s'il contient au moins une lecon. */
    public boolean hasLessons() {
        return modules.stream().anyMatch(m -> !m.getLessons().isEmpty());
    }

    public int countLessons() {
        return modules.stream().mapToInt(m -> m.getLessons().size()).sum();
    }

    /**
     * Toutes les lecons dans l'ordre du cours : modules tries par orderIndex, puis lecons du module.
     * C'est cet ordre qui definit les prerequis (une lecon s'ouvre quand la precedente est terminee).
     */
    public List<Lesson> orderedLessons() {
        return modules.stream()
                .sorted(Comparator.comparing(CourseModule::getOrderIndex))
                .flatMap(m -> m.getLessons().stream())
                .toList();
    }

    /** Lecon EXERCISE qui reference cet exercice de la Sandbox. */
    public Optional<Lesson> findExerciseLesson(String exerciseId) {
        return orderedLessons().stream()
                .filter(l -> l.getType() == LessonType.EXERCISE && exerciseId.equals(l.getExerciseRefId()))
                .findFirst();
    }

    /** Module qui contient la lecon. */
    public Optional<CourseModule> findModuleOfLesson(String lessonId) {
        return modules.stream().filter(m -> m.findLesson(lessonId).isPresent()).findFirst();
    }

    /** +publish() du diagramme. */
    public void publish() {
        this.isPublished = true;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public DifficultyLevel getDifficulty() { return difficulty; }
    public void setDifficulty(DifficultyLevel difficulty) { this.difficulty = difficulty; }

    public String getInstructorId() { return instructorId; }
    public void setInstructorId(String instructorId) { this.instructorId = instructorId; }

    public Boolean getIsPublished() { return isPublished; }
    public void setIsPublished(Boolean isPublished) { this.isPublished = isPublished; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public List<CourseModule> getModules() { return modules; }
    public void setModules(List<CourseModule> modules) { this.modules = modules; }
}
