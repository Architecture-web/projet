package com.skillquest.course.web;

import com.skillquest.course.config.OpenApiConfig;
import com.skillquest.course.dto.CourseRequest;
import com.skillquest.course.dto.CourseSummary;
import com.skillquest.course.dto.PageResponse;
import com.skillquest.course.domain.Course;
import com.skillquest.course.domain.DifficultyLevel;
import com.skillquest.course.service.CourseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * Ressource "courses". URI = nom au pluriel, l'action est portee par la methode HTTP.
 *
 * L'utilisateur et son role viennent du JWT emis par auth-service (champs sub et roles).
 */
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/courses")
@Tag(name = "Courses", description = "Catalogue de formations")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @Operation(summary = "Liste paginee des cours avec filtres")
    @GetMapping
    public PageResponse<CourseSummary> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) DifficultyLevel difficulty,
            @RequestParam(required = false) Boolean published,
            @RequestParam(required = false) String instructorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.search(q, difficulty, published, instructorId, page, size, UserIds.roleOf(jwt));
    }

    @Operation(summary = "Detail complet d'un cours et de son plan (modules + lecons)")
    @GetMapping("/{id}")
    public Course getById(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.getVisible(id, UserIds.from(jwt), UserIds.roleOf(jwt));   // brouillon -> 404 pour un apprenant
    }

    @Operation(summary = "Creer un cours (Instructeur)")
    @PostMapping
    public ResponseEntity<Course> create(
            @Valid @RequestBody CourseRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        Course created = courseService.create(request, UserIds.from(jwt), UserIds.roleOf(jwt));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);   // 201 Created + en-tete Location
    }

    @Operation(summary = "Modifier un cours (remplacement complet : titre, slug, description, difficulte)")
    @PutMapping("/{id}")
    public Course update(
            @PathVariable String id,
            @Valid @RequestBody CourseRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.update(id, request, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Publier un cours (modification partielle)")
    @PatchMapping("/{id}/publish")
    public Course publish(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.publish(id, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Supprimer un cours")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        courseService.delete(id, UserIds.from(jwt), UserIds.roleOf(jwt));
        return ResponseEntity.noContent().build();   // 204 No Content
    }
}
