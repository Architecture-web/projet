package com.skillquest.community.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Réponse ou commentaire imbriqué dans un fil de discussion.
 */
@Document(collection = "thread_comments")
public class ThreadComment {

    @Id
    private String id;
    @Indexed
    private String threadId;
    private String parentCommentId;
    private String authorId;
    private String authorName;
    private String contentMarkdown;
    private int score;
    private boolean accepted;
    private Instant createdAt = Instant.now();

    public ThreadComment() {
    }

    public ThreadComment(String threadId, String parentCommentId, String authorId, String authorName, String contentMarkdown) {
        this.threadId = threadId;
        this.parentCommentId = parentCommentId;
        this.authorId = authorId;
        this.authorName = authorName;
        this.contentMarkdown = contentMarkdown;
        this.createdAt = Instant.now();
    }

    public int addScore(int delta) {
        this.score += delta;
        return this.score;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getThreadId() { return threadId; }
    public void setThreadId(String threadId) { this.threadId = threadId; }
    public String getParentCommentId() { return parentCommentId; }
    public void setParentCommentId(String parentCommentId) { this.parentCommentId = parentCommentId; }
    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getContentMarkdown() { return contentMarkdown; }
    public void setContentMarkdown(String contentMarkdown) { this.contentMarkdown = contentMarkdown; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public boolean isAccepted() { return accepted; }
    public void setAccepted(boolean accepted) { this.accepted = accepted; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
