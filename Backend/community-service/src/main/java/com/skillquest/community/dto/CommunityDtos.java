package com.skillquest.community.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.skillquest.community.domain.ReportStatus;
import com.skillquest.community.domain.ReportTargetType;
import com.skillquest.community.domain.ResourceType;
import com.skillquest.community.domain.TargetType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Contrats de requêtes et réponses JSON pour l'API Community.
 */
public final class CommunityDtos {

    private CommunityDtos() {
    }

    public record CreateThreadRequest(
            TargetType targetType,
            String targetId,
            String authorId,
            String authorName,
            @NotBlank(message = "Le titre est obligatoire") String title,
            @NotBlank(message = "Le contenu est obligatoire") String contentMarkdown,
            List<String> tags) {
    }

    public record CreateCommentRequest(
            String parentCommentId,
            String authorId,
            String authorName,
            @NotBlank(message = "Le commentaire ne peut pas être vide") String contentMarkdown) {
    }

    public record VoteRequest(
            String voterId,
            @NotNull(message = "La valeur du vote (1 ou -1) est obligatoire") Integer value) {
    }

    public record VoteResponse(
            String commentId,
            int newScore,
            boolean eventPublished) {
    }

    public record ThreadSummaryDto(
            String id,
            TargetType targetType,
            String targetId,
            String authorId,
            String authorName,
            String authorAvatarUrl,
            boolean enrichedFromAuthService,
            boolean authorMentorVerified,
            double authorMentorRating,
            boolean enrichedFromMentorshipService,
            String title,
            String contentMarkdown,
            List<String> tags,
            int upvotesCount,
            int repliesCount,
            boolean resolved,
            String acceptedCommentId,
            Instant createdAt) {
    }

    public record CommentDto(
            String id,
            String threadId,
            String parentCommentId,
            String authorId,
            String authorName,
            String authorAvatarUrl,
            boolean enrichedFromAuthService,
            String contentMarkdown,
            int score,
            boolean accepted,
            Instant createdAt) {
    }

    public record ThreadDetailsDto(
            ThreadSummaryDto thread,
            List<CommentDto> comments) {
    }

    public record CreateStudyGroupRequest(
            @NotBlank(message = "Le nom du groupe est obligatoire") String name,
            @NotBlank(message = "La description est obligatoire") String description,
            String topicTag,
            String courseId,
            String eventId,
            String creatorId,
            boolean isPrivate) {
    }

    public record JoinStudyGroupRequest(String userId) {
    }

    public record StudyGroupDto(
            String id,
            String name,
            String description,
            String topicTag,
            String courseId,
            String eventId,
            String creatorId,
            String creatorName,
            boolean enrichedFromAuthService,
            Set<String> memberIds,
            Set<String> certifiedMentorIds,
            int membersCount,
            boolean isPrivate,
            Instant createdAt) {
    }

    public record ShareResourceRequest(
            String authorId,
            String authorName,
            @NotBlank(message = "Le titre de la ressource est obligatoire") String title,
            ResourceType resourceType,
            @NotBlank(message = "Le contenu ou lien est obligatoire") String contentOrUrl,
            List<String> tags) {
    }

    public record SharedResourceDto(
            String id,
            String groupId,
            String authorId,
            String authorName,
            String authorAvatarUrl,
            boolean enrichedFromAuthService,
            String title,
            ResourceType resourceType,
            String contentOrUrl,
            List<String> tags,
            int likesCount,
            Instant createdAt) {
    }

    public record CreateAbuseReportRequest(
            @NotNull(message = "Le type de cible est obligatoire") ReportTargetType targetType,
            @NotBlank(message = "L'identifiant du contenu signalé est obligatoire") String targetContentId,
            @NotBlank(message = "L'identifiant de l'utilisateur ciblé est obligatoire") String targetUserId,
            String reporterId,
            @NotBlank(message = "Le motif du signalement est obligatoire") String reason) {
    }

    public record AbuseReportResponse(
            String reportId,
            ReportTargetType targetType,
            String targetContentId,
            String targetUserId,
            String reporterId,
            String reason,
            ReportStatus status,
            boolean eventPublishedToRabbitMq,
            Instant reportedAt) {
    }

    /**
     * Contrat REST synchrone exposé pour mentorship-service : GET /api/community/users/{userId}/stats
     */
    public record UserCommunityStatsDto(
            String userId,
            int threadsCount,
            int commentsCount,
            int acceptedSolutionsCount,
            int totalUpvotes,
            int sharedResourcesCount,
            int abuseReportsAgainstCount,
            int reputationScore,
            boolean eligibleForMentorship) {
    }

    // ---- Contrats CRUD & Backoffice Admin ----

    public record UpdateThreadRequest(
            @NotBlank(message = "Le titre est obligatoire") String title,
            @NotBlank(message = "Le contenu est obligatoire") String contentMarkdown,
            TargetType targetType,
            String targetId,
            List<String> tags,
            Boolean resolved) {
    }

    public record UpdateCommentRequest(
            @NotBlank(message = "Le contenu du commentaire est obligatoire") String contentMarkdown,
            Boolean accepted) {
    }

    public record UpdateStudyGroupRequest(
            @NotBlank(message = "Le nom du groupe est obligatoire") String name,
            @NotBlank(message = "La description est obligatoire") String description,
            String topicTag,
            String courseId,
            String eventId,
            Boolean isPrivate) {
    }

    public record UpdateSharedResourceRequest(
            @NotBlank(message = "Le titre est obligatoire") String title,
            ResourceType resourceType,
            @NotBlank(message = "Le contenu ou lien est obligatoire") String contentOrUrl,
            List<String> tags) {
    }

    public record UpdateReportStatusRequest(
            @NotNull(message = "Le statut du signalement est obligatoire") ReportStatus status) {
    }

    public record CommunityAdminOverviewDto(
            long threadsCount,
            long resolvedThreadsCount,
            long commentsCount,
            long groupsCount,
            long resourcesCount,
            long pendingReportsCount,
            long totalReportsCount) {
    }
}
