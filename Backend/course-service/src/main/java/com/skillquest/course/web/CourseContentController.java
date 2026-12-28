package com.skillquest.course.web;

import com.skillquest.course.config.OpenApiConfig;
import com.skillquest.course.dto.LessonRequest;
import com.skillquest.course.dto.ModuleRequest;
import com.skillquest.course.domain.CourseModule;
import com.skillquest.course.domain.Lesson;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * Sous-ressources hierarchiques :
 *   /api/courses/{courseId}/modules/{moduleId}
 *   /api/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}
 */
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/courses/{courseId}/modules")
@Tag(name = "Modules & Lessons", description = "Plan du cours : modules et lecons")
public class CourseContentController {

    private final CourseService courseService;

    public CourseContentController(CourseService courseService) {
        this.courseService = courseService;
    }

    // ------------------------- MODULES -------------------------

    @Operation(summary = "Ajouter un module a un cours")
    @PostMapping
    public ResponseEntity<CourseModule> addModule(
            @PathVariable String courseId,
            @Valid @RequestBody ModuleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        CourseModule module = courseService.addModule(courseId, request, UserIds.from(jwt), UserIds.roleOf(jwt));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{moduleId}").buildAndExpand(module.getModuleId()).toUri();
        return ResponseEntity.created(location).body(module);
    }

    @Operation(summary = "Modifier un module")
    @PutMapping("/{moduleId}")
    public CourseModule updateModule(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @Valid @RequestBody ModuleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.updateModule(courseId, moduleId, request, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Supprimer un module (et ses lecons)")
    @DeleteMapping("/{moduleId}")
    public ResponseEntity<Void> deleteModule(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @AuthenticationPrincipal Jwt jwt) {
        courseService.deleteModule(courseId, moduleId, UserIds.from(jwt), UserIds.roleOf(jwt));
        return ResponseEntity.noContent().build();
    }

    // ------------------------- LECONS -------------------------

    @Operation(summary = "Lire une lecon")
    @GetMapping("/{moduleId}/lessons/{lessonId}")
    public Lesson getLesson(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.getLesson(courseId, moduleId, lessonId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Ajouter une lecon a un module")
    @PostMapping("/{moduleId}/lessons")
    public ResponseEntity<Lesson> addLesson(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @Valid @RequestBody LessonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        Lesson lesson = courseService.addLesson(courseId, moduleId, request, UserIds.from(jwt), UserIds.roleOf(jwt));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{lessonId}").buildAndExpand(lesson.getLessonId()).toUri();
        return ResponseEntity.created(location).body(lesson);
    }

    @Operation(summary = "Modifier une lecon")
    @PutMapping("/{moduleId}/lessons/{lessonId}")
    public Lesson updateLesson(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId,
            @Valid @RequestBody LessonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return courseService.updateLesson(courseId, moduleId, lessonId, request, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Supprimer une lecon")
    @DeleteMapping("/{moduleId}/lessons/{lessonId}")
    public ResponseEntity<Void> deleteLesson(
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt) {
        courseService.deleteLesson(courseId, moduleId, lessonId, UserIds.from(jwt), UserIds.roleOf(jwt));
        return ResponseEntity.noContent().build();
    }
}
