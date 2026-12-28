package com.skillquest.course.web;

import com.skillquest.course.config.OpenApiConfig;
import com.skillquest.course.dto.EnrollmentSummary;
import com.skillquest.course.dto.ExerciseInfo;
import com.skillquest.course.dto.LearnerProgress;
import com.skillquest.course.dto.ProgressResponse;
import com.skillquest.course.dto.ProgressUpdate;
import com.skillquest.course.service.ProgressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Inscription, progression (UserProgress du blueprint) et lien avec la Sandbox.
 */
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/courses")
@Tag(name = "Progress", description = "Inscription, progression et prerequis")
public class ProgressController {

    private final ProgressService progressService;

    public ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    @Operation(summary = "S'inscrire a un cours publie")
    @PostMapping("/{courseId}/enroll")
    public ResponseEntity<ProgressResponse> enroll(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(progressService.enroll(courseId, UserIds.from(jwt), UserIds.roleOf(jwt)));
    }

    @Operation(summary = "Se desinscrire (la progression est effacee)")
    @DeleteMapping("/{courseId}/enroll")
    public ResponseEntity<Void> unenroll(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt) {
        progressService.unenroll(courseId, UserIds.from(jwt));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Ma progression dans un cours (lecons terminees, verrouillees, %)")
    @GetMapping("/{courseId}/progress")
    public ProgressResponse progress(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt) {
        return progressService.getProgress(courseId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Marquer une lecon TEXT ou VIDEO terminee (prerequis respectes)")
    @PutMapping("/{courseId}/progress/lessons/{lessonId}")
    public ProgressResponse completeLesson(
            @PathVariable String courseId,
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt) {
        return progressService.completeLesson(courseId, lessonId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Sauvegarder l'avancement (contrat commun de l'equipe)")
    @PutMapping("/{courseId}/progress")
    public ProgressUpdate.Response saveProgress(
            @PathVariable String courseId,
            @Valid @RequestBody ProgressUpdate.Request request,
            @AuthenticationPrincipal Jwt jwt) {
        return ProgressUpdate.Response.from(progressService.completeLesson(
                courseId, request.completedLessonId(), UserIds.from(jwt), UserIds.roleOf(jwt)));
    }

    @Operation(summary = "Mes cours (inscriptions + pourcentage)")
    @GetMapping("/enrollments/me")
    public List<EnrollmentSummary> myEnrollments(
            @AuthenticationPrincipal Jwt jwt) {
        return progressService.myEnrollments(UserIds.from(jwt));
    }

    @Operation(summary = "Avancement des inscrits (auteur du cours ou admin)")
    @GetMapping("/{courseId}/learners")
    public List<LearnerProgress> learners(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt) {
        return progressService.learners(courseId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Informations d'un exercice (utilise par le Code Execution Service)")
    @GetMapping("/exercises/{exerciseId}")
    public ExerciseInfo exercise(
            @PathVariable String exerciseId,
            @AuthenticationPrincipal Jwt jwt) {
        return progressService.exerciseInfo(exerciseId, UserIds.from(jwt));
    }
}
