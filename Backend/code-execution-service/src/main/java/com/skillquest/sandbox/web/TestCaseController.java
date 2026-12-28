package com.skillquest.sandbox.web;

import com.skillquest.sandbox.config.OpenApiConfig;
import com.skillquest.sandbox.dto.TestCaseRequest;
import com.skillquest.sandbox.domain.TestCase;
import com.skillquest.sandbox.service.TestCaseService;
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
import java.util.List;
import java.util.UUID;

/**
 * CRUD des cas de test, sous-ressource d'un exercice :
 *   /api/exercises/{exerciseId}/test-cases/{id}
 * exerciseId = le "exerciseRefId" des lecons EXERCISE du Course Service.
 */
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/exercises/{exerciseId}/test-cases")
@Tag(name = "Test cases", description = "Cas de test des exercices (Instructeur)")
public class TestCaseController {

    private final TestCaseService testCaseService;

    public TestCaseController(TestCaseService testCaseService) {
        this.testCaseService = testCaseService;
    }

    @Operation(summary = "Lister les cas de test (tests caches visibles seulement par l'instructeur)")
    @GetMapping
    public List<TestCase> list(
            @PathVariable String exerciseId,
            @AuthenticationPrincipal Jwt jwt) {
        return testCaseService.list(exerciseId, UserIds.roleOf(jwt));
    }

    @Operation(summary = "Lire un cas de test")
    @GetMapping("/{id}")
    public TestCase get(
            @PathVariable String exerciseId,
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return testCaseService.get(exerciseId, id, UserIds.roleOf(jwt));
    }

    @Operation(summary = "Creer un cas de test (Instructeur)")
    @PostMapping
    public ResponseEntity<TestCase> create(
            @PathVariable String exerciseId,
            @Valid @RequestBody TestCaseRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        TestCase created = testCaseService.create(exerciseId, request, UserIds.from(jwt), UserIds.roleOf(jwt));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Modifier un cas de test (Instructeur)")
    @PutMapping("/{id}")
    public TestCase update(
            @PathVariable String exerciseId,
            @PathVariable UUID id,
            @Valid @RequestBody TestCaseRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return testCaseService.update(exerciseId, id, request, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Supprimer un cas de test (Instructeur)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable String exerciseId,
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        testCaseService.delete(exerciseId, id, UserIds.from(jwt), UserIds.roleOf(jwt));
        return ResponseEntity.noContent().build();
    }
}
