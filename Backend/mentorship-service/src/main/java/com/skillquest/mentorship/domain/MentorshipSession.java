package com.skillquest.mentorship.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mentorship_sessions")
public class MentorshipSession {

    @Id
    private UUID id;

    @Column(name = "slot_id", nullable = false, unique = true)
    private UUID slotId;

    @Column(name = "mentor_user_id", nullable = false, length = 128)
    private String mentorUserId;

    @Column(name = "mentor_name", nullable = false, length = 160)
    private String mentorName;

    @Column(name = "mentee_user_id", nullable = false, length = 128)
    private String menteeUserId;

    @Column(name = "mentee_name", nullable = false, length = 160)
    private String menteeName;

    @Column(nullable = false, length = 240)
    private String topic;

    @Column(name = "community_thread_id", length = 128)
    private String communityThreadId;

    @Column(name = "study_group_id", length = 128)
    private String studyGroupId;

    @Column(name = "meeting_link", nullable = false, length = 300)
    private String meetingLink;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SessionStatus status;

    private Integer rating;

    @Column(length = 1500)
    private String feedback;

    @Column(name = "summary_markdown", length = 4000)
    private String summaryMarkdown;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected MentorshipSession() {
    }

    public MentorshipSession(
            UUID slotId,
            String mentorUserId,
            String mentorName,
            String menteeUserId,
            String menteeName,
            String topic,
            String communityThreadId,
            String studyGroupId,
            Instant scheduledAt) {
        this.id = UUID.randomUUID();
        this.slotId = slotId;
        this.mentorUserId = mentorUserId;
        this.mentorName = mentorName;
        this.menteeUserId = menteeUserId;
        this.menteeName = menteeName;
        this.topic = topic;
        this.communityThreadId = communityThreadId;
        this.studyGroupId = studyGroupId;
        this.meetingLink = "https://meet.jit.si/skillquest-mentorship-" + this.id.toString().substring(0, 8);
        this.status = SessionStatus.SCHEDULED;
        this.scheduledAt = scheduledAt;
    }

    public void complete(Integer rating, String feedback, String summaryMarkdown) {
        this.status = SessionStatus.COMPLETED;
        this.rating = rating;
        this.feedback = feedback;
        this.summaryMarkdown = summaryMarkdown;
        this.completedAt = Instant.now();
    }

    public void cancel() {
        this.status = SessionStatus.CANCELLED;
    }

    public void updateDetails(String topic, String meetingLink, SessionStatus status,
                              Integer rating, String feedback, String summaryMarkdown) {
        if (topic != null && !topic.isBlank()) {
            this.topic = topic.trim();
        }
        if (meetingLink != null && !meetingLink.isBlank()) {
            this.meetingLink = meetingLink.trim();
        }
        if (status != null) {
            this.status = status;
            if (status == SessionStatus.COMPLETED && this.completedAt == null) {
                this.completedAt = Instant.now();
            }
        }
        if (rating != null) {
            this.rating = rating;
        }
        if (feedback != null) {
            this.feedback = feedback;
        }
        if (summaryMarkdown != null) {
            this.summaryMarkdown = summaryMarkdown;
        }
    }

    public UUID getId() { return id; }
    public UUID getSlotId() { return slotId; }
    public String getMentorUserId() { return mentorUserId; }
    public String getMentorName() { return mentorName; }
    public String getMenteeUserId() { return menteeUserId; }
    public String getMenteeName() { return menteeName; }
    public String getTopic() { return topic; }
    public String getCommunityThreadId() { return communityThreadId; }
    public String getStudyGroupId() { return studyGroupId; }
    public String getMeetingLink() { return meetingLink; }
    public SessionStatus getStatus() { return status; }
    public Integer getRating() { return rating; }
    public String getFeedback() { return feedback; }
    public String getSummaryMarkdown() { return summaryMarkdown; }
    public Instant getScheduledAt() { return scheduledAt; }
    public Instant getCompletedAt() { return completedAt; }
}
