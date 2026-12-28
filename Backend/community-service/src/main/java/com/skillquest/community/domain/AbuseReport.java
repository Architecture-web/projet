package com.skillquest.community.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Signalement d'un comportement abusif ou contenu inapproprié sur la communauté.
 */
@Document(collection = "abuse_reports")
public class AbuseReport {

    @Id
    private String id;
    private ReportTargetType targetType;
    private String targetContentId;
    private String targetUserId;
    private String reporterId;
    private String reason;
    private ReportStatus status = ReportStatus.PENDING;
    private Instant reportedAt = Instant.now();

    public AbuseReport() {
    }

    public AbuseReport(ReportTargetType targetType, String targetContentId,
                       String targetUserId, String reporterId, String reason) {
        this.targetType = targetType;
        this.targetContentId = targetContentId;
        this.targetUserId = targetUserId;
        this.reporterId = reporterId;
        this.reason = reason;
        this.status = ReportStatus.PENDING;
        this.reportedAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public ReportTargetType getTargetType() { return targetType; }
    public void setTargetType(ReportTargetType targetType) { this.targetType = targetType; }
    public String getTargetContentId() { return targetContentId; }
    public void setTargetContentId(String targetContentId) { this.targetContentId = targetContentId; }
    public String getTargetUserId() { return targetUserId; }
    public void setTargetUserId(String targetUserId) { this.targetUserId = targetUserId; }
    public String getReporterId() { return reporterId; }
    public void setReporterId(String reporterId) { this.reporterId = reporterId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public ReportStatus getStatus() { return status; }
    public void setStatus(ReportStatus status) { this.status = status; }
    public Instant getReportedAt() { return reportedAt; }
    public void setReportedAt(Instant reportedAt) { this.reportedAt = reportedAt; }
}
