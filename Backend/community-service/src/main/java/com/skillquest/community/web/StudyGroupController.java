package com.skillquest.community.web;

import java.util.List;

import com.skillquest.community.config.OpenApiConfig;
import com.skillquest.community.dto.CommunityDtos.CreateStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.JoinStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.ShareResourceRequest;
import com.skillquest.community.dto.CommunityDtos.SharedResourceDto;
import com.skillquest.community.dto.CommunityDtos.StudyGroupDto;
import com.skillquest.community.dto.CommunityDtos.UpdateSharedResourceRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateStudyGroupRequest;
import com.skillquest.community.service.StudyGroupService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/community")
@Tag(name = "Groupes d'étude & Ressources", description = "Cercles d'entraide et partage de fiches/ressources")
public class StudyGroupController {

    private final StudyGroupService studyGroupService;
    private final CurrentUserResolver userResolver;

    public StudyGroupController(StudyGroupService studyGroupService, CurrentUserResolver userResolver) {
        this.studyGroupService = studyGroupService;
        this.userResolver = userResolver;
    }

    @GetMapping("/groups")
    @Operation(summary = "Lister les groupes d'étude")
    public List<StudyGroupDto> listGroups(@RequestParam(required = false) String topicTag) {
        return studyGroupService.listGroups(topicTag);
    }

    @PostMapping("/groups")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Créer un groupe d'étude")
    public ResponseEntity<StudyGroupDto> createGroup(
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody CreateStudyGroupRequest request) {
        String creatorId = userResolver.resolveUserId(authentication, gatewayUserId, request.creatorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(studyGroupService.createGroup(creatorId, request));
    }

    @PostMapping("/groups/{id}/join")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Rejoindre un groupe d'étude")
    public StudyGroupDto joinGroup(
            @PathVariable String id,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @RequestBody(required = false) JoinStudyGroupRequest request) {
        String bodyUserId = request == null ? null : request.userId();
        String userId = userResolver.resolveUserId(authentication, gatewayUserId, bodyUserId);
        return studyGroupService.joinGroup(id, userId);
    }

    @GetMapping("/groups/{id}/resources")
    @Operation(summary = "Lister les ressources partagées d'un groupe")
    public List<SharedResourceDto> listResources(@PathVariable String id) {
        return studyGroupService.listResources(id);
    }

    @PostMapping("/groups/{id}/resources")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Partager une fiche, un résumé ou un lien dans un groupe (publie GroupResourceSharedEvent)")
    public ResponseEntity<SharedResourceDto> shareResource(
            @PathVariable String id,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody ShareResourceRequest request) {
        String authorId = userResolver.resolveUserId(authentication, gatewayUserId, request.authorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(studyGroupService.shareResource(id, authorId, request));
    }

    @PostMapping("/resources/{id}/like")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Aimer une ressource partagée")
    public SharedResourceDto likeResource(@PathVariable String id) {
        return studyGroupService.likeResource(id);
    }

    @PutMapping("/groups/{id}")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Modifier un groupe d'étude")
    public StudyGroupDto updateGroup(@PathVariable String id, @Valid @RequestBody UpdateStudyGroupRequest request) {
        return studyGroupService.updateGroup(id, request);
    }

    @DeleteMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Supprimer un groupe d'étude")
    public void deleteGroup(@PathVariable String id) {
        studyGroupService.deleteGroup(id);
    }

    @PutMapping("/resources/{id}")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Modifier une ressource partagée")
    public SharedResourceDto updateResource(@PathVariable String id, @Valid @RequestBody UpdateSharedResourceRequest request) {
        return studyGroupService.updateResource(id, request);
    }

    @DeleteMapping("/resources/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Supprimer une ressource partagée")
    public void deleteResource(@PathVariable String id) {
        studyGroupService.deleteResource(id);
    }
}
