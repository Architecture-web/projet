package com.skillquest.course.service;

import com.skillquest.course.dto.CourseRequest;
import com.skillquest.course.dto.CourseSummary;
import com.skillquest.course.dto.LessonRequest;
import com.skillquest.course.dto.ModuleRequest;
import com.skillquest.course.dto.PageResponse;
import com.skillquest.course.exception.BadRequestException;
import com.skillquest.course.exception.ConflictException;
import com.skillquest.course.exception.ResourceNotFoundException;
import com.skillquest.course.domain.Course;
import com.skillquest.course.domain.CourseModule;
import com.skillquest.course.domain.DifficultyLevel;
import com.skillquest.course.domain.Lesson;
import com.skillquest.course.domain.LessonType;
import com.skillquest.course.messaging.EventPublisher;
import com.skillquest.course.messaging.ExerciseCreatedEvent;
import com.skillquest.course.repository.CourseRepository;
import com.skillquest.course.repository.UserProgressRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Logique metier du catalogue. Le controleur ne fait que traduire HTTP <-> Java ;
 * les regles (droits, unicite du slug, publication...) sont ici.
 */
@Service
public class CourseService {

    private static final int MAX_PAGE_SIZE = 100;
    static final int DEFAULT_EXERCISE_POINTS = 100;

    private final CourseRepository courseRepository;
    private final UserProgressRepository progressRepository;
    private final MongoTemplate mongoTemplate;
    private final EventPublisher eventPublisher;

    public CourseService(CourseRepository courseRepository, UserProgressRepository progressRepository,
                         MongoTemplate mongoTemplate, EventPublisher eventPublisher) {
        this.courseRepository = courseRepository;
        this.progressRepository = progressRepository;
        this.mongoTemplate = mongoTemplate;
        this.eventPublisher = eventPublisher;
    }

    // =====================================================================
    // COURS
    // =====================================================================

    /**
     * GET /api/courses : liste paginee avec filtres facultatifs.
     * Un apprenant (ou un visiteur) ne voit QUE les cours publies, quel que soit le filtre demande.
     */
    public PageResponse<CourseSummary> search(String q, DifficultyLevel difficulty, Boolean published,
                                              String instructorId, int page, int size, String role) {
        if (!Access.isStaff(role)) {
            published = true;
        }
        if (page < 0) {
            throw new BadRequestException("Le parametre 'page' doit etre >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Le parametre 'size' doit etre entre 1 et " + MAX_PAGE_SIZE);
        }

        Query query = new Query();
        if (q != null && !q.isBlank()) {
            // recherche "contient", insensible a la casse, sur le titre
            query.addCriteria(Criteria.where("title").regex(Pattern.quote(q.trim()), "i"));
        }
        if (difficulty != null) {
            query.addCriteria(Criteria.where("difficulty").is(difficulty));
        }
        if (published != null) {
            query.addCriteria(Criteria.where("isPublished").is(published));
        }
        if (instructorId != null && !instructorId.isBlank()) {
            query.addCriteria(Criteria.where("instructorId").is(instructorId));
        }

        long total = mongoTemplate.count(query, Course.class);   // compter AVANT d'appliquer la pagination

        query.with(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        List<CourseSummary> content = mongoTemplate.find(query, Course.class)
                .stream()
                .map(CourseSummary::from)
                .toList();

        int totalPages = (int) Math.ceil((double) total / size);
        return new PageResponse<>(content, page, size, total, totalPages);
    }

    /** Lecture interne, sans controle de visibilite. */
    public Course getById(String id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours " + id + " introuvable"));
    }

    /**
     * GET /api/courses/{id} : detail complet (modules + lecons).
     * Un brouillon n'est visible que par son auteur et l'administrateur : pour les autres, 404
     * (on ne revele pas qu'il existe).
     */
    public Course getVisible(String id, String userId, String role) {
        Course course = getById(id);
        if (!Boolean.TRUE.equals(course.getIsPublished()) && !Access.canManage(course, userId, role)) {
            throw new ResourceNotFoundException("Cours " + id + " introuvable");
        }
        return course;
    }

    /** Le cours qui contient la lecon EXERCISE de cet exercice (exerciseRefId). */
    public Optional<Course> findByExercise(String exerciseId) {
        Query query = new Query(Criteria.where("modules.lessons.exerciseRefId").is(exerciseId));
        return mongoTemplate.find(query, Course.class).stream()
                .filter(c -> c.findExerciseLesson(exerciseId).isPresent())
                .findFirst();
    }

    /** POST /api/courses */
    public Course create(CourseRequest request, String userId, String role) {
        Access.requireInstructor(userId, role);

        String slug = resolveSlug(request);
        if (courseRepository.existsBySlug(slug)) {
            throw new ConflictException("Le slug '" + slug + "' est deja utilise par un autre cours");
        }

        Course course = new Course();
        course.setTitle(request.title().trim());
        course.setSlug(slug);
        course.setDescription(request.description());
        course.setDifficulty(request.difficulty());
        course.setInstructorId(userId);
        course.setIsPublished(false);           // un cours nait toujours en brouillon
        course.setCreatedAt(Instant.now());
        return courseRepository.save(course);
    }

    /** PUT /api/courses/{id} : remplace les informations du cours (pas ses modules). */
    public Course update(String id, CourseRequest request, String userId, String role) {
        Course course = loadForEdit(id, userId, role);

        String slug = resolveSlug(request);
        if (courseRepository.existsBySlugAndIdNot(slug, id)) {
            throw new ConflictException("Le slug '" + slug + "' est deja utilise par un autre cours");
        }

        course.setTitle(request.title().trim());
        course.setSlug(slug);
        course.setDescription(request.description());
        course.setDifficulty(request.difficulty());
        return courseRepository.save(course);
    }

    /** PATCH /api/courses/{id}/publish */
    public Course publish(String id, String userId, String role) {
        Course course = loadForEdit(id, userId, role);

        if (!course.hasLessons()) {
            throw new ConflictException("Impossible de publier un cours sans aucune lecon");
        }
        course.publish();
        return courseRepository.save(course);
    }

    /** DELETE /api/courses/{id} : supprime aussi les inscriptions (sinon elles pointeraient dans le vide). */
    public void delete(String id, String userId, String role) {
        Course course = loadForEdit(id, userId, role);
        progressRepository.deleteByCourseId(course.getId());
        courseRepository.delete(course);
    }

    // =====================================================================
    // MODULES (imbriques dans le cours)
    // =====================================================================

    public CourseModule addModule(String courseId, ModuleRequest request, String userId, String role) {
        Course course = loadForEdit(courseId, userId, role);

        CourseModule module = new CourseModule();
        module.setModuleId(UUID.randomUUID().toString());
        module.setTitle(request.title().trim());
        module.setOrderIndex(request.orderIndex());
        course.addModule(module);

        courseRepository.save(course);
        return module;
    }

    public CourseModule updateModule(String courseId, String moduleId, ModuleRequest request,
                                     String userId, String role) {
        Course course = loadForEdit(courseId, userId, role);
        CourseModule module = findModule(course, moduleId);

        module.setTitle(request.title().trim());
        module.setOrderIndex(request.orderIndex());
        course.sortModules();

        courseRepository.save(course);
        return module;
    }

    public void deleteModule(String courseId, String moduleId, String userId, String role) {
        Course course = loadForEdit(courseId, userId, role);
        if (!course.removeModule(moduleId)) {
            throw new ResourceNotFoundException("Module " + moduleId + " introuvable dans le cours " + courseId);
        }
        courseRepository.save(course);
    }

    // =====================================================================
    // LECONS (imbriquees dans un module)
    // =====================================================================

    public Lesson getLesson(String courseId, String moduleId, String lessonId, String userId, String role) {
        Course course = getVisible(courseId, userId, role);
        return findLesson(findModule(course, moduleId), lessonId);
    }

    public Lesson addLesson(String courseId, String moduleId, LessonRequest request,
                            String userId, String role) {
        validateLessonContent(request);
        Course course = loadForEdit(courseId, userId, role);
        CourseModule module = findModule(course, moduleId);
        requireUniqueExercise(request, null);

        Lesson lesson = new Lesson();
        lesson.setLessonId(UUID.randomUUID().toString());
        copy(request, lesson);
        module.addLesson(lesson);

        courseRepository.save(course);
        announceExercise(course, lesson, null);
        return lesson;
    }

    public Lesson updateLesson(String courseId, String moduleId, String lessonId, LessonRequest request,
                               String userId, String role) {
        validateLessonContent(request);
        Course course = loadForEdit(courseId, userId, role);
        Lesson lesson = findLesson(findModule(course, moduleId), lessonId);
        requireUniqueExercise(request, lessonId);

        String previousExerciseId = lesson.getExerciseRefId();
        copy(request, lesson);

        courseRepository.save(course);
        announceExercise(course, lesson, previousExerciseId);
        return lesson;
    }

    public void deleteLesson(String courseId, String moduleId, String lessonId, String userId, String role) {
        Course course = loadForEdit(courseId, userId, role);
        CourseModule module = findModule(course, moduleId);
        if (!module.removeLesson(lessonId)) {
            throw new ResourceNotFoundException("Lecon " + lessonId + " introuvable dans le module " + moduleId);
        }
        courseRepository.save(course);
    }

    // =====================================================================
    // Methodes utilitaires
    // =====================================================================

    /** Annonce un nouvel exercice (ExerciseCreatedEvent) ; rien si la lecon n'en ajoute pas. */
    private void announceExercise(Course course, Lesson lesson, String previousExerciseId) {
        String exerciseId = lesson.getExerciseRefId();
        if (exerciseId != null && !exerciseId.equals(previousExerciseId)) {
            eventPublisher.publishExerciseCreated(new ExerciseCreatedEvent(UUID.randomUUID(), course.getId(),
                    lesson.getLessonId(), exerciseId, lesson.getTitle(), Instant.now()));
        }
    }

    private Course loadForEdit(String courseId, String userId, String role) {
        Access.requireInstructor(userId, role);
        Course course = getById(courseId);
        Access.requireOwner(course, userId, role);
        return course;
    }

    /**
     * Un exerciseRefId identifie UN exercice de la Sandbox : il ne peut apparaitre que dans une seule
     * lecon de tout le catalogue (sinon on ne saurait pas quel cours mettre a jour quand il est reussi).
     */
    private void requireUniqueExercise(LessonRequest r, String currentLessonId) {
        if (r.type() != LessonType.EXERCISE) {
            return;
        }
        String exerciseId = r.exerciseRefId().trim();
        findByExercise(exerciseId)
                .flatMap(c -> c.findExerciseLesson(exerciseId))
                .filter(l -> !l.getLessonId().equals(currentLessonId))
                .ifPresent(l -> {
                    throw new ConflictException("L'exercice '" + exerciseId
                            + "' est deja utilise par la lecon « " + l.getTitle() + " »");
                });
    }

    private CourseModule findModule(Course course, String moduleId) {
        return course.findModule(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Module " + moduleId + " introuvable dans le cours " + course.getId()));
    }

    private Lesson findLesson(CourseModule module, String lessonId) {
        return module.findLesson(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Lecon " + lessonId + " introuvable dans le module " + module.getModuleId()));
    }

    /** Le contenu obligatoire depend du type de lecon. */
    private void validateLessonContent(LessonRequest r) {
        if (r.type() == LessonType.TEXT && isBlank(r.contentMarkdown())) {
            throw new BadRequestException("Une lecon TEXT doit avoir un contentMarkdown");
        }
        if (r.type() == LessonType.VIDEO && isBlank(r.videoUrl())) {
            throw new BadRequestException("Une lecon VIDEO doit avoir un videoUrl");
        }
        if (r.type() == LessonType.EXERCISE && isBlank(r.exerciseRefId())) {
            throw new BadRequestException("Une lecon EXERCISE doit avoir un exerciseRefId");
        }
    }

    private void copy(LessonRequest r, Lesson lesson) {
        boolean exercise = r.type() == LessonType.EXERCISE;
        lesson.setTitle(r.title().trim());
        lesson.setType(r.type());
        lesson.setContentMarkdown(r.contentMarkdown());
        lesson.setVideoUrl(r.type() == LessonType.VIDEO ? r.videoUrl() : null);
        lesson.setDurationMinutes(r.durationMinutes());
        // les champs d'exercice n'ont de sens que pour une lecon EXERCISE
        lesson.setExerciseRefId(exercise ? r.exerciseRefId().trim() : null);
        lesson.setPoints(exercise ? (r.points() != null ? r.points() : DEFAULT_EXERCISE_POINTS) : null);
        lesson.setMaxAttempts(exercise ? r.maxAttempts() : null);
    }

    private String resolveSlug(CourseRequest request) {
        return isBlank(request.slug()) ? slugify(request.title()) : request.slug();
    }

    /** "Java pour Débutants !" -> "java-pour-debutants" */
    static String slugify(String text) {
        String slug = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")          // retire les accents
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")      // tout le reste devient un tiret
                .replaceAll("(^-+)|(-+$)", "");     // pas de tiret au debut / a la fin
        return slug.isEmpty() ? "cours-" + UUID.randomUUID().toString().substring(0, 8) : slug;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
