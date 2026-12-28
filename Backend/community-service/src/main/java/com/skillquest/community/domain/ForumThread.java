package com.skillquest.community.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Fil de discussion Q&A rattaché à un cours, un webinaire ou un sujet général.
 */
@Document(collection = "forum_threads")
public class ForumThread {

    @Id
    private String id;
    private TargetType targetType = TargetType.GENERAL;
    @Indexed
    private String targetId;
    @Indexed
    private String authorId;
    private String authorName;
    private String title;
    private String contentMarkdown;
    private List<String> tags = new ArrayList<>();
    private int upvotesCount;
    private int repliesCount;
    private boolean resolved;
    private String acceptedCommentId;
    private Instant createdAt = Instant.now();

    public ForumThread() {
    }

    public ForumThread(TargetType targetType, String targetId, String authorId, String authorName,
                       String title, String contentMarkdown, List<String> tags) {
        this.targetType = targetType == null ? TargetType.GENERAL : targetType;
        this.targetId = targetId;
        this.authorId = authorId;
        this.authorName = authorName;
        this.title = title;
        this.contentMarkdown = contentMarkdown;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.createdAt = Instant.now();
    }

    public void upvote() {
        this.upvotesCount++;
    }

    public void incrementReplies() {
        this.repliesCount++;
    }

    public void markResolved(String commentId) {
        this.resolved = true;
        this.acceptedCommentId = commentId;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public TargetType getTargetType() { return targetType; }
    public void setTargetType(TargetType targetType) { this.targetType = targetType; }
    public String getTargetId() { return targetId; }
    public void setTargetId(String targetId) { this.targetId = targetId; }
    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContentMarkdown() { return contentMarkdown; }
    public void setContentMarkdown(String contentMarkdown) { this.contentMarkdown = contentMarkdown; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public int getUpvotesCount() { return upvotesCount; }
    public void setUpvotesCount(int upvotesCount) { this.upvotesCount = upvotesCount; }
    public int getRepliesCount() { return repliesCount; }
    public void setRepliesCount(int repliesCount) { this.repliesCount = repliesCount; }
    public boolean isResolved() { return resolved; }
    public void setResolved(boolean resolved) { this.resolved = resolved; }
    public String getAcceptedCommentId() { return acceptedCommentId; }
    public void setAcceptedCommentId(String acceptedCommentId) { this.acceptedCommentId = acceptedCommentId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
