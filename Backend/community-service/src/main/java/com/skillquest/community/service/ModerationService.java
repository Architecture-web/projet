package com.skillquest.community.service;

import java.util.List;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ReportStatus;
import com.skillquest.community.dto.CommunityDtos.AbuseReportResponse;
import com.skillquest.community.dto.CommunityDtos.CreateAbuseReportRequest;
import com.skillquest.community.exception.BadRequestException;
import com.skillquest.community.exception.ResourceNotFoundException;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.messaging.UserReportedAbuseEvent;
import com.skillquest.community.repository.CommunityStores.AbuseReportStore;

import org.springframework.stereotype.Service;

/**
 * Enregistrement des signalements d'abus et notification asynchrone vers auth-service.
 */
@Service
public class ModerationService {

    private final AbuseReportStore reportRepository;
    private final CommunityEventPublisher eventPublisher;

    public ModerationService(AbuseReportStore reportRepository, CommunityEventPublisher eventPublisher) {
        this.reportRepository = reportRepository;
        this.eventPublisher = eventPublisher;
    }

    public AbuseReportResponse reportAbuse(String reporterId, CreateAbuseReportRequest request) {
        if (reporterId.equals(request.targetUserId())) {
            throw new BadRequestException("Vous ne pouvez pas vous signaler vous-même");
        }
        AbuseReport report = new AbuseReport(
                request.targetType(),
                request.targetContentId(),
                request.targetUserId(),
                reporterId,
                request.reason().trim());
        AbuseReport saved = reportRepository.save(report);

        boolean published = eventPublisher.publishAbuseReported(UserReportedAbuseEvent.create(
                saved.getTargetUserId(),
                saved.getReason(),
                saved.getReporterId()));
        return toResponse(saved, published);
    }

    public List<AbuseReportResponse> listReports() {
        return reportRepository.findAllByOrderByReportedAtDesc().stream()
                .map(report -> toResponse(report, true))
                .toList();
    }

    public AbuseReportResponse updateReportStatus(String reportId, ReportStatus status) {
        AbuseReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Signalement introuvable : " + reportId));
        report.setStatus(status);
        return toResponse(reportRepository.save(report), true);
    }

    public void deleteReport(String reportId) {
        reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Signalement introuvable : " + reportId));
        reportRepository.deleteById(reportId);
    }

    private AbuseReportResponse toResponse(AbuseReport report, boolean published) {
        return new AbuseReportResponse(
                report.getId(),
                report.getTargetType(),
                report.getTargetContentId(),
                report.getTargetUserId(),
                report.getReporterId(),
                report.getReason(),
                report.getStatus(),
                published,
                report.getReportedAt());
    }
}
