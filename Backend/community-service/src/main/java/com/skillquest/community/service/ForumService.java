package com.skillquest.community.service;

import java.util.List;

import com.skillquest.community.client.AuthClient;
import com.skillquest.community.client.AuthClient.AuthUserSummary;
import com.skillquest.community.client.MentorshipClient;
import com.skillquest.community.client.MentorshipClient.MentorStatusSummary;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ThreadComment;
import com.skillquest.community.dto.CommunityDtos.CommentDto;
import com.skillquest.community.dto.CommunityDtos.CreateCommentRequest;
import com.skillquest.community.dto.CommunityDtos.CreateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.ThreadDetailsDto;
import com.skillquest.community.dto.CommunityDtos.ThreadSummaryDto;
import com.skillquest.community.dto.CommunityDtos.UpdateCommentRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.VoteResponse;
import com.skillquest.community.exception.BadRequestException;
import com.skillquest.community.exception.ForbiddenException;
import com.skillquest.community.exception.ResourceNotFoundException;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.messaging.HelpfulCommentVotedEvent;
import com.skillquest.community.messaging.SolutionAcceptedEvent;
import com.skillquest.community.repository.CommunityStores.ForumThreadStore;
import com.skillquest.community.repository.CommunityStores.ThreadCommentStore;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Gestion des discussions Q&A, commentaires imbriqués, votes et résolution.
 */
@Service
public class ForumService {

    private final ForumThreadStore threadRepository;
    private final ThreadCommentStore commentRepository;
    private final AuthClient authClient;
    private final MentorshipClient mentorshipClient;
    private final CommunityEventPublisher eventPublisher;

    @Autowired
    public ForumService(
            ForumThreadStore threadRepository,
            ThreadCommentStore commentRepository,
            AuthClient authClient,
            MentorshipClient mentorshipClient,
            CommunityEventPublisher eventPublisher) {
        this.threadRepository = threadRepository;
        this.commentRepository = commentRepository;
        this.authClient = authClient;
        this.mentorshipClient = mentorshipClient;
        this.eventPublisher = eventPublisher;
    }

    public List<ThreadSummaryDto> listThreads(String targetId, String tag) {
        List<ForumThread> threads;
        if (targetId != null && !targetId.isBlank()) {
            threads = threadRepository.findByTargetIdOrderByCreatedAtDesc(targetId);
        } else if (tag != null && !tag.isBlank()) {
            threads = threadRepository.findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(tag);
        } else {
            threads = threadRepository.findAllByOrderByCreatedAtDesc();
        }
        return threads.stream().map(this::toThreadDto).toList();
    }

    public ThreadSummaryDto createThread(String authorId, CreateThreadRequest request) {
        AuthUserSummary summary = authClient.fetchUserSummary(authorId, request.authorName());
        ForumThread thread = new ForumThread(
                request.targetType(),
                request.targetId(),
                summary.id(),
                summary.fullName(),
                request.title().trim(),
                request.contentMarkdown().trim(),
                request.tags());
        ForumThread saved = threadRepository.save(thread);
        return toThreadDto(saved, summary);
    }

    public ThreadDetailsDto getThreadDetails(String threadId) {
        ForumThread thread = findThreadOrThrow(threadId);
        ThreadSummaryDto threadDto = toThreadDto(thread);
        List<CommentDto> comments = commentRepository.findByThreadIdOrderByCreatedAtAsc(threadId).stream()
                .map(this::toCommentDto)
                .toList();
        return new ThreadDetailsDto(threadDto, comments);
    }

    public ThreadSummaryDto upvoteThread(String threadId) {
        ForumThread thread = findThreadOrThrow(threadId);
        thread.upvote();
        return toThreadDto(threadRepository.save(thread));
    }

    public CommentDto addComment(String threadId, String authorId, CreateCommentRequest request) {
        ForumThread thread = findThreadOrThrow(threadId);
        if (request.parentCommentId() != null && !request.parentCommentId().isBlank()) {
            ThreadComment parent = commentRepository.findById(request.parentCommentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Commentaire parent introuvable : " + request.parentCommentId()));
            if (!threadId.equals(parent.getThreadId())) {
                throw new BadRequestException("Le commentaire parent n'appartient pas à ce fil de discussion");
            }
        }
        AuthUserSummary summary = authClient.fetchUserSummary(authorId, request.authorName());
        ThreadComment comment = new ThreadComment(
                threadId,
                request.parentCommentId(),
                summary.id(),
                summary.fullName(),
                request.contentMarkdown().trim());
        ThreadComment saved = commentRepository.save(comment);
        thread.incrementReplies();
        threadRepository.save(thread);
        return toCommentDto(saved, summary);
    }

    public VoteResponse voteComment(String commentId, String voterId, int value) {
        if (value != 1 && value != -1) {
            throw new BadRequestException("La valeur du vote doit être 1 ou -1");
        }
        ThreadComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire introuvable : " + commentId));
        int newScore = comment.addScore(value);
        commentRepository.save(comment);

        boolean published = false;
        if (value == 1) {
            published = eventPublisher.publishCommentUpvoted(HelpfulCommentVotedEvent.create(
                    comment.getId(),
                    comment.getThreadId(),
                    comment.getAuthorId(),
                    voterId,
                    newScore));
        }
        return new VoteResponse(comment.getId(), newScore, published);
    }

    public ThreadSummaryDto resolveThread(String threadId, String commentId, String requesterId) {
        ForumThread thread = findThreadOrThrow(threadId);
        ThreadComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire introuvable : " + commentId));
        if (!threadId.equals(comment.getThreadId())) {
            throw new BadRequestException("Ce commentaire n'appartient pas au fil " + threadId);
        }
        if (requesterId != null && !requesterId.isBlank() && !requesterId.equals(thread.getAuthorId())) {
            throw new ForbiddenException("Seul l'auteur du fil peut valider la meilleure réponse");
        }
        comment.setAccepted(true);
        commentRepository.save(comment);
        thread.markResolved(commentId);
        ForumThread saved = threadRepository.save(thread);
        eventPublisher.publishSolutionAccepted(SolutionAcceptedEvent.create(
                saved.getId(), comment.getId(), comment.getAuthorId(), saved.getTitle()));
        return toThreadDto(saved);
    }

    public ThreadSummaryDto updateThread(String threadId, UpdateThreadRequest request) {
        ForumThread thread = findThreadOrThrow(threadId);
        thread.setTitle(request.title().trim());
        thread.setContentMarkdown(request.contentMarkdown().trim());
        if (request.targetType() != null) {
            thread.setTargetType(request.targetType());
        }
        if (request.targetId() != null) {
            thread.setTargetId(request.targetId());
        }
        if (request.tags() != null) {
            thread.setTags(new java.util.ArrayList<>(request.tags()));
        }
        if (request.resolved() != null) {
            thread.setResolved(request.resolved());
        }
        return toThreadDto(threadRepository.save(thread));
    }

    public void deleteThread(String threadId) {
        findThreadOrThrow(threadId);
        commentRepository.deleteByThreadId(threadId);
        threadRepository.deleteById(threadId);
    }

    public List<CommentDto> listAllComments() {
        return commentRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toCommentDto)
                .toList();
    }

    public CommentDto updateComment(String commentId, UpdateCommentRequest request) {
        ThreadComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire introuvable : " + commentId));
        comment.setContentMarkdown(request.contentMarkdown().trim());
        if (request.accepted() != null) {
            comment.setAccepted(request.accepted());
        }
        return toCommentDto(commentRepository.save(comment));
    }

    public void deleteComment(String commentId) {
        ThreadComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire introuvable : " + commentId));
        commentRepository.deleteById(commentId);
        threadRepository.findById(comment.getThreadId()).ifPresent(thread -> {
            thread.setRepliesCount(Math.max(0, thread.getRepliesCount() - 1));
            threadRepository.save(thread);
        });
    }

    private ForumThread findThreadOrThrow(String threadId) {
        return threadRepository.findById(threadId)
                .orElseThrow(() -> new ResourceNotFoundException("Fil de discussion introuvable : " + threadId));
    }

    private ThreadSummaryDto toThreadDto(ForumThread thread) {
        AuthUserSummary summary = authClient.fetchUserSummary(thread.getAuthorId(), thread.getAuthorName());
        return toThreadDto(thread, summary);
    }

    private ThreadSummaryDto toThreadDto(ForumThread thread, AuthUserSummary summary) {
        MentorStatusSummary mentor = mentorshipClient != null
                ? mentorshipClient.fetchMentorStatus(thread.getAuthorId())
                : MentorStatusSummary.empty();
        return new ThreadSummaryDto(
                thread.getId(),
                thread.getTargetType(),
                thread.getTargetId(),
                thread.getAuthorId(),
                summary.fullName(),
                summary.avatarUrl(),
                summary.enrichedFromAuthService(),
                mentor.verified(),
                mentor.averageRating(),
                mentor.syncedFromMentorshipService(),
                thread.getTitle(),
                thread.getContentMarkdown(),
                thread.getTags(),
                thread.getUpvotesCount(),
                thread.getRepliesCount(),
                thread.isResolved(),
                thread.getAcceptedCommentId(),
                thread.getCreatedAt());
    }

    private CommentDto toCommentDto(ThreadComment comment) {
        AuthUserSummary summary = authClient.fetchUserSummary(comment.getAuthorId(), comment.getAuthorName());
        return toCommentDto(comment, summary);
    }

    private CommentDto toCommentDto(ThreadComment comment, AuthUserSummary summary) {
        return new CommentDto(
                comment.getId(),
                comment.getThreadId(),
                comment.getParentCommentId(),
                comment.getAuthorId(),
                summary.fullName(),
                summary.avatarUrl(),
                summary.enrichedFromAuthService(),
                comment.getContentMarkdown(),
                comment.getScore(),
                comment.isAccepted(),
                comment.getCreatedAt());
    }
}
