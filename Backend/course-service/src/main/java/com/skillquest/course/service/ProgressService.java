package com.skillquest.course.service;

import com.skillquest.course.client.AuthClient;
import com.skillquest.course.dto.EnrollmentSummary;
import com.skillquest.course.dto.ExerciseInfo;
import com.skillquest.course.dto.LearnerProgress;
import com.skillquest.course.dto.LessonProgress;
import com.skillquest.course.dto.ProgressResponse;
import com.skillquest.course.messaging.CourseCompletedEvent;
import com.skillquest.course.messaging.EventPublisher;
import com.skillquest.course.exception.ConflictException;
import com.skillquest.course.exception.ForbiddenException;
import com.skillquest.course.exception.ResourceNotFoundException;
import com.skillquest.course.domain.Course;
import com.skillquest.course.domain.Lesson;
import com.skillquest.course.domain.LessonType;
import com.skillquest.course.domain.UserProgress;
import com.skillquest.course.repository.UserProgressRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Regles metier de l'apprentissage :
 *  - inscription a un cours publie (une seule fois) ;
 *  - progression : une lecon TEXT / VIDEO se termine a la main, une lecon EXERCISE
 *    se termine automatiquement quand la Sandbox annonce la reussite (RabbitMQ) ;
 *  - prerequis : une lecon ne s'ouvre que si la precedente (dans l'ordre du cours) est terminee ;
 *  - fin du cours : toutes les lecons terminees -> CourseCompletedEvent.
 */
@Service
public class ProgressService {

    private static final Logger log = LoggerFactory.getLogger(ProgressService.class);

    private final CourseService courseService;
    private final UserProgressRepository progressRepository;
    private final EventPublisher eventPublisher;
    private final AuthClient authClient;

    public ProgressService(CourseService courseService, UserProgressRepository progressRepository,
                           EventPublisher eventPublisher, AuthClient authClient) {
        this.courseService = courseService;
        this.progressRepository = progressRepository;
        this.eventPublisher = eventPublisher;
        this.authClient = authClient;
    }

    // =====================================================================
    // INSCRIPTION
    // =====================================================================

    /** POST /api/courses/{id}/enroll */
    public ProgressResponse enroll(String courseId, String userId, String role) {
        Access.requireUser(userId);
        Course course = courseService.getVisible(courseId, userId, role);
        if (!Boolean.TRUE.equals(course.getIsPublished())) {
            throw new ConflictException("On ne peut s'inscrire qu'a un cours publie");
        }
        if (progressRepository.existsByUserIdAndCourseId(userId, courseId)) {
            throw new ConflictException("Tu es deja inscrit a ce cours");
        }
        UserProgress progress = progressRepository.save(new UserProgress(userId, courseId));
        return toResponse(course, progress);
    }

    /** DELETE /api/courses/{id}/enroll : se desinscrire (la progression est effacee). */
    public void unenroll(String courseId, String userId) {
        Access.requireUser(userId);
        progressRepository.delete(findProgress(courseId, userId));
    }

    // =====================================================================
    // PROGRESSION
    // =====================================================================

    /** GET /api/courses/{id}/progress */
    public ProgressResponse getProgress(String courseId, String userId, String role) {
        Access.requireUser(userId);
        Course course = courseService.getVisible(courseId, userId, role);
        return toResponse(course, findProgress(courseId, userId));
    }

    /** PUT /api/courses/{id}/progress/lessons/{lessonId} : marquer une lecon TEXT ou VIDEO terminee. */
    public ProgressResponse completeLesson(String courseId, String lessonId, String userId, String role) {
        Access.requireUser(userId);
        Course course = courseService.getVisible(courseId, userId, role);
        UserProgress progress = findProgress(courseId, userId);
        List<Lesson> lessons = course.orderedLessons();
        int index = indexOf(lessons, lessonId);
        if (index < 0) {
            throw new ResourceNotFoundException("Lecon " + lessonId + " introuvable dans ce cours");
        }
        Lesson lesson = lessons.get(index);

        if (progress.hasCompleted(lessonId)) {
            return toResponse(course, progress);            // deja terminee : rien a faire (idempotent)
        }
        if (lesson.getType() == LessonType.EXERCISE) {
            throw new ConflictException(
                    "Un exercice se valide en reussissant tous ses tests dans la Sandbox");
        }
        if (isLocked(lessons, index, progress)) {
            throw new ConflictException("Lecon verrouillee : termine d'abord « "
                    + lessons.get(index - 1).getTitle() + " »");
        }

        progress.complete(lessonId);
        checkCourseCompleted(course, progress);
        return toResponse(course, progressRepository.save(progress));
    }

    /**
     * Appelee par le consommateur RabbitMQ (CodeSolutionPassedEvent).
     * Le verrou a deja ete verifie par la Sandbox au moment de la soumission.
     */
    public void completeExerciseFromEvent(String userId, String exerciseId) {
        Optional<Course> found = courseService.findByExercise(exerciseId);
        if (found.isEmpty()) {
            log.warn("Exercice {} rattache a aucun cours : evenement ignore", exerciseId);
            return;
        }
        Course course = found.get();
        Optional<UserProgress> maybe = progressRepository.findByUserIdAndCourseId(userId, course.getId());
        if (maybe.isEmpty()) {
            log.info("{} n'est pas inscrit au cours {} : progression non mise a jour", userId, course.getId());
            return;
        }
        UserProgress progress = maybe.get();
        Lesson lesson = course.findExerciseLesson(exerciseId).orElseThrow();
        progress.complete(lesson.getLessonId());
        checkCourseCompleted(course, progress);
        progressRepository.save(progress);
        log.info("Progression de {} dans « {} » : {}%", userId, course.getTitle(),
                percent(course.orderedLessons(), progress));
    }

    /** GET /api/courses/enrollments/me : les cours de l'apprenant connecte. */
    public List<EnrollmentSummary> myEnrollments(String userId) {
        Access.requireUser(userId);
        List<EnrollmentSummary> result = new ArrayList<>();
        for (UserProgress p : progressRepository.findByUserIdOrderByLastActivityAtDesc(userId)) {
            Optional<Course> course = findCourse(p.getCourseId());
            if (course.isEmpty()) {
                continue;
            }
            Course c = course.get();
            List<Lesson> lessons = c.orderedLessons();
            String next = lessons.stream()
                    .filter(l -> !p.hasCompleted(l.getLessonId()))
                    .map(Lesson::getTitle)
                    .findFirst().orElse(null);
            result.add(new EnrollmentSummary(c.getId(), c.getTitle(), c.getDifficulty(), lessons.size(),
                    countCompleted(lessons, p), percent(lessons, p), next, p.getEnrolledAt(), p.getCompletedAt()));
        }
        return result;
    }

    /** GET /api/courses/{id}/learners : avancement de chaque inscrit (auteur du cours ou admin). */
    public List<LearnerProgress> learners(String courseId, String userId, String role) {
        Access.requireInstructor(userId, role);
        Course course = courseService.getById(courseId);
        Access.requireOwner(course, userId, role);
        List<Lesson> lessons = course.orderedLessons();
        return progressRepository.findByCourseId(courseId).stream()
                .map(p -> new LearnerProgress(p.getUserId(), countCompleted(lessons, p), lessons.size(),
                        percent(lessons, p), p.getEnrolledAt(), p.getLastActivityAt(), p.getCompletedAt()))
                .toList();
    }

    // =====================================================================
    // EXERCICES : lien avec la Sandbox (REST synchrone)
    // =====================================================================

    /** GET /api/courses/exercises/{exerciseId} : appele par le Code Execution Service. */
    public ExerciseInfo exerciseInfo(String exerciseId, String userId) {
        Course course = courseService.findByExercise(exerciseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "L'exercice '" + exerciseId + "' n'est rattache a aucune lecon"));
        List<Lesson> lessons = course.orderedLessons();
        Lesson lesson = course.findExerciseLesson(exerciseId).orElseThrow();
        int index = indexOf(lessons, lesson.getLessonId());
        String moduleId = course.findModuleOfLesson(lesson.getLessonId())
                .map(m -> m.getModuleId()).orElse(null);

        Optional<UserProgress> progress = (userId == null || userId.isBlank())
                ? Optional.empty()
                : progressRepository.findByUserIdAndCourseId(userId, course.getId());
        boolean enrolled = progress.isPresent();
        boolean locked = enrolled && isLocked(lessons, index, progress.get());
        boolean completed = enrolled && progress.get().hasCompleted(lesson.getLessonId());
        String previous = index > 0 ? lessons.get(index - 1).getTitle() : null;

        int points = lesson.getPoints() != null ? lesson.getPoints() : CourseService.DEFAULT_EXERCISE_POINTS;
        return new ExerciseInfo(exerciseId, course.getId(), course.getTitle(),
                Boolean.TRUE.equals(course.getIsPublished()), course.getInstructorId(), moduleId,
                lesson.getLessonId(), lesson.getTitle(), points, lesson.getMaxAttempts(),
                enrolled, locked, completed, previous);
    }

    // =====================================================================
    // utilitaires
    // =====================================================================

    private UserProgress findProgress(String courseId, String userId) {
        return progressRepository.findByUserIdAndCourseId(userId, courseId)
                .orElseThrow(() -> new ForbiddenException("Tu n'es pas inscrit a ce cours"));
    }

    private Optional<Course> findCourse(String courseId) {
        try {
            return Optional.of(courseService.getById(courseId));
        } catch (ResourceNotFoundException e) {
            return Optional.empty();
        }
    }

    /** Fin du cours : la premiere fois que toutes les lecons sont terminees. */
    private void checkCourseCompleted(Course course, UserProgress progress) {
        List<Lesson> lessons = course.orderedLessons();
        if (progress.getCompletedAt() == null && !lessons.isEmpty()
                && countCompleted(lessons, progress) == lessons.size()) {
            progress.setCompletedAt(Instant.now());
            eventPublisher.publishCourseCompleted(CourseCompletedEvent.of(
                    progress.getUserId(), course.getId(), course.getTitle(),
                    authClient.fetchFullName(progress.getUserId()).orElse(null), progress.getCompletedAt()));
        }
    }

    /** Prerequis : verrouillee si la lecon precedente n'est pas terminee. */
    private static boolean isLocked(List<Lesson> lessons, int index, UserProgress progress) {
        return index > 0 && !progress.hasCompleted(lessons.get(index - 1).getLessonId());
    }

    private static int indexOf(List<Lesson> lessons, String lessonId) {
        for (int i = 0; i < lessons.size(); i++) {
            if (lessons.get(i).getLessonId().equals(lessonId)) {
                return i;
            }
        }
        return -1;
    }

    /** On ne compte que les lecons qui existent encore (une lecon supprimee ne compte plus). */
    private static int countCompleted(List<Lesson> lessons, UserProgress p) {
        return (int) lessons.stream().filter(l -> p.hasCompleted(l.getLessonId())).count();
    }

    private static int percent(List<Lesson> lessons, UserProgress p) {
        return lessons.isEmpty() ? 0 : Math.round(countCompleted(lessons, p) * 100f / lessons.size());
    }

    private ProgressResponse toResponse(Course course, UserProgress p) {
        List<Lesson> lessons = course.orderedLessons();
        List<LessonProgress> items = new ArrayList<>();
        String next = null;
        for (int i = 0; i < lessons.size(); i++) {
            Lesson l = lessons.get(i);
            boolean done = p.hasCompleted(l.getLessonId());
            boolean locked = !done && isLocked(lessons, i, p);
            if (next == null && !done) {
                next = l.getLessonId();
            }
            String moduleId = course.findModuleOfLesson(l.getLessonId()).map(m -> m.getModuleId()).orElse(null);
            items.add(new LessonProgress(l.getLessonId(), moduleId, l.getTitle(), l.getType(), done, locked));
        }
        return new ProgressResponse(course.getId(), course.getTitle(), p.getUserId(), p.getEnrolledAt(),
                p.getCompletedAt(), lessons.size(), countCompleted(lessons, p), percent(lessons, p), next, items);
    }
}
