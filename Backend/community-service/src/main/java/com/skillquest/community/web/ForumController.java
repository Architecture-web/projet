package com.skillquest.community.web;

import java.util.List;

import com.skillquest.community.config.OpenApiConfig;
import com.skillquest.community.dto.CommunityDtos.CommentDto;
import com.skillquest.community.dto.CommunityDtos.CreateCommentRequest;
import com.skillquest.community.dto.CommunityDtos.CreateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.ThreadDetailsDto;
import com.skillquest.community.dto.CommunityDtos.ThreadSummaryDto;
import com.skillquest.community.dto.CommunityDtos.UpdateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.VoteRequest;
import com.skillquest.community.dto.CommunityDtos.VoteResponse;
import com.skillquest.community.service.ForumService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/community")
@Tag(name = "Forum Q&A", description = "Discussions par cours/webinaire, réponses imbriquées, votes et résolution")
public class ForumController {

    private final ForumService forumService;
    private final CurrentUserResolver userResolver;

    public ForumController(ForumService forumService, CurrentUserResolver userResolver) {
        this.forumService = forumService;
        this.userResolver = userResolver;
    }

    @GetMapping("/threads")
    @Operation(summary = "Lister les discussions", description = "Filtre optionnel par targetId (cours/webinaire) ou tag")
    public List<ThreadSummaryDto> listThreads(
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String tag) {
        return forumService.listThreads(targetId, tag);
    }

    @PostMapping("/threads")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Créer un fil de discussion")
    public ResponseEntity<ThreadSummaryDto> createThread(
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody CreateThreadRequest request) {
        String authorId = userResolver.resolveUserId(authentication, gatewayUserId, request.authorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(forumService.createThread(authorId, request));
    }

    @GetMapping("/threads/{id}")
    @Operation(summary = "Consulter un fil avec ses commentaires et l'auteur enrichi via auth-service (REST synchrone)")
    public ThreadDetailsDto getThreadDetails(@PathVariable String id) {
        return forumService.getThreadDetails(id);
    }

    @PostMapping("/threads/{id}/upvote")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Voter pour un fil de discussion")
    public ThreadSummaryDto upvoteThread(@PathVariable String id) {
        return forumService.upvoteThread(id);
    }

    @PostMapping("/threads/{id}/comments")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Ajouter une réponse (ou réponse imbriquée via parentCommentId)")
    public ResponseEntity<CommentDto> addComment(
            @PathVariable String id,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody CreateCommentRequest request) {
        String authorId = userResolver.resolveUserId(authentication, gatewayUserId, request.authorId());
        return ResponseEntity.status(HttpStatus.CREATED).body(forumService.addComment(id, authorId, request));
    }

    @PostMapping("/comments/{id}/vote")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Voter (+1 / -1) pour une réponse utile (publie HelpfulCommentVotedEvent si +1)")
    public VoteResponse voteComment(
            @PathVariable String id,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody VoteRequest request) {
        String voterId = userResolver.resolveUserId(authentication, gatewayUserId, request.voterId());
        return forumService.voteComment(id, voterId, request.value());
    }

    @PatchMapping("/threads/{threadId}/resolve/{commentId}")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Marquer une réponse comme solution acceptée")
    public ThreadSummaryDto resolveThread(
            @PathVariable String threadId,
            @PathVariable String commentId,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId) {
        String requesterId = userResolver.resolveOptionalUserId(authentication, gatewayUserId);
        return forumService.resolveThread(threadId, commentId, requesterId);
    }

    @PutMapping("/threads/{id}")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Modifier un fil de discussion")
    public ThreadSummaryDto updateThread(@PathVariable String id, @Valid @RequestBody UpdateThreadRequest request) {
        return forumService.updateThread(id, request);
    }

    @DeleteMapping("/threads/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Supprimer un fil de discussion")
    public void deleteThread(@PathVariable String id) {
        forumService.deleteThread(id);
    }
}
