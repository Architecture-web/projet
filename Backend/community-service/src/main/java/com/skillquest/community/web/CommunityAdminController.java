package com.skillquest.community.web;

import java.util.List;

import com.skillquest.community.config.OpenApiConfig;
import com.skillquest.community.dto.CommunityDtos.AbuseReportResponse;
import com.skillquest.community.dto.CommunityDtos.CommentDto;
import com.skillquest.community.dto.CommunityDtos.CommunityAdminOverviewDto;
import com.skillquest.community.dto.CommunityDtos.CreateStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.CreateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.ShareResourceRequest;
import com.skillquest.community.dto.CommunityDtos.SharedResourceDto;
import com.skillquest.community.dto.CommunityDtos.StudyGroupDto;
import com.skillquest.community.dto.CommunityDtos.ThreadSummaryDto;
import com.skillquest.community.dto.CommunityDtos.UpdateCommentRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateReportStatusRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateSharedResourceRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateThreadRequest;
import com.skillquest.community.service.CommunityAdminService;
import com.skillquest.community.service.ForumService;
import com.skillquest.community.service.ModerationService;
import com.skillquest.community.service.StudyGroupService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API Backoffice Administrateur pour community-service.
 * Réservée au rôle {@code ROLE_ADMIN} (voir {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/community/admin")
@Tag(name = "Administration Community", description = "Backoffice CRUD complet (Threads, Commentaires, Groupes, Ressources, Modération) — ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expiré"),
        @ApiResponse(responseCode = "403", description = "Rôle ROLE_ADMIN requis")
})
public class CommunityAdminController {

    private static final String DEFAULT_ADMIN_ID = "admin-skillquest";

    private final CommunityAdminService adminService;
    private final ForumService forumService;
    private final StudyGroupService studyGroupService;
    private final ModerationService moderationService;
    private final CurrentUserResolver userResolver;

    public CommunityAdminController(
            CommunityAdminService adminService,
            ForumService forumService,
            StudyGroupService studyGroupService,
            ModerationService moderationService,
            CurrentUserResolver userResolver) {
        this.adminService = adminService;
        this.forumService = forumService;
        this.studyGroupService = studyGroupService;
        this.moderationService = moderationService;
        this.userResolver = userResolver;
    }

    @GetMapping("/overview")
    @Operation(summary = "Indicateurs KPI du backoffice Community")
    public CommunityAdminOverviewDto overview() {
        return adminService.getOverview();
    }

    // ---- CRUD Threads ----

    @GetMapping("/threads")
    @Operation(summary = "Lister tous les fils de discussion")
    public List<ThreadSummaryDto> listThreads() {
        return forumService.listThreads(null, null);
    }

    @PostMapping("/threads")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un fil de discussion depuis le backoffice")
    public ThreadSummaryDto createThread(
            Authentication auth,
            @RequestHeader(value = "X-User-Id", required = false) String gwUser,
            @Valid @RequestBody CreateThreadRequest request) {
        String authorId = resolveAdminOrFallback(auth, gwUser, request.authorId());
        return forumService.createThread(authorId, request);
    }

    @PutMapping("/threads/{id}")
    @Operation(summary = "Modifier un fil de discussion")
    public ThreadSummaryDto updateThread(@PathVariable String id, @Valid @RequestBody UpdateThreadRequest request) {
        return forumService.updateThread(id, request);
    }

    @DeleteMapping("/threads/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un fil de discussion et ses commentaires")
    public void deleteThread(@PathVariable String id) {
        forumService.deleteThread(id);
    }

    // ---- CRUD Commentaires ----

    @GetMapping("/comments")
    @Operation(summary = "Lister tous les commentaires")
    public List<CommentDto> listComments() {
        return forumService.listAllComments();
    }

    @PutMapping("/comments/{id}")
    @Operation(summary = "Modifier un commentaire")
    public CommentDto updateComment(@PathVariable String id, @Valid @RequestBody UpdateCommentRequest request) {
        return forumService.updateComment(id, request);
    }

    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un commentaire")
    public void deleteComment(@PathVariable String id) {
        forumService.deleteComment(id);
    }

    // ---- CRUD Groupes d'étude ----

    @GetMapping("/groups")
    @Operation(summary = "Lister tous les groupes d'étude")
    public List<StudyGroupDto> listGroups() {
        return studyGroupService.listGroups(null);
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un groupe d'étude depuis le backoffice")
    public StudyGroupDto createGroup(
            Authentication auth,
            @RequestHeader(value = "X-User-Id", required = false) String gwUser,
            @Valid @RequestBody CreateStudyGroupRequest request) {
        String creatorId = resolveAdminOrFallback(auth, gwUser, request.creatorId());
        return studyGroupService.createGroup(creatorId, request);
    }

    @PutMapping("/groups/{id}")
    @Operation(summary = "Modifier un groupe d'étude")
    public StudyGroupDto updateGroup(@PathVariable String id, @Valid @RequestBody UpdateStudyGroupRequest request) {
        return studyGroupService.updateGroup(id, request);
    }

    @DeleteMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un groupe d'étude et ses ressources")
    public void deleteGroup(@PathVariable String id) {
        studyGroupService.deleteGroup(id);
    }

    // ---- CRUD Ressources Partagées ----

    @GetMapping("/resources")
    @Operation(summary = "Lister toutes les ressources partagées")
    public List<SharedResourceDto> listResources() {
        return studyGroupService.listAllResources();
    }

    @PostMapping("/groups/{groupId}/resources")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Publier une ressource officielle dans un groupe")
    public SharedResourceDto createResource(
            @PathVariable String groupId,
            Authentication auth,
            @RequestHeader(value = "X-User-Id", required = false) String gwUser,
            @Valid @RequestBody ShareResourceRequest request) {
        String authorId = resolveAdminOrFallback(auth, gwUser, request.authorId());
        return studyGroupService.adminCreateResource(groupId, authorId, request);
    }

    @PutMapping("/resources/{id}")
    @Operation(summary = "Modifier une ressource partagée")
    public SharedResourceDto updateResource(@PathVariable String id, @Valid @RequestBody UpdateSharedResourceRequest request) {
        return studyGroupService.updateResource(id, request);
    }

    @DeleteMapping("/resources/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une ressource partagée")
    public void deleteResource(@PathVariable String id) {
        studyGroupService.deleteResource(id);
    }

    // ---- CRUD Modération & Signalements ----

    @GetMapping("/reports")
    @Operation(summary = "Lister tous les signalements d'abus")
    public List<AbuseReportResponse> listReports() {
        return moderationService.listReports();
    }

    @PatchMapping("/reports/{id}/status")
    @Operation(summary = "Traiter un signalement (PENDING / REVIEWED / DISMISSED)")
    public AbuseReportResponse updateReportStatus(
            @PathVariable String id,
            @Valid @RequestBody UpdateReportStatusRequest request) {
        return moderationService.updateReportStatus(id, request.status());
    }

    @DeleteMapping("/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un signalement")
    public void deleteReport(@PathVariable String id) {
        moderationService.deleteReport(id);
    }

    private String resolveAdminOrFallback(Authentication auth, String gwUser, String bodyUser) {
        String resolved = userResolver.resolveOptionalUserId(auth, gwUser);
        if (resolved != null && !resolved.isBlank()) {
            return resolved;
        }
        return (bodyUser != null && !bodyUser.isBlank()) ? bodyUser.trim() : DEFAULT_ADMIN_ID;
    }
}
