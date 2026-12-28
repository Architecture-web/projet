package com.skillquest.community.service;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ReportStatus;
import com.skillquest.community.domain.ReportTargetType;
import com.skillquest.community.dto.CommunityDtos.AbuseReportResponse;
import com.skillquest.community.dto.CommunityDtos.CreateAbuseReportRequest;
import com.skillquest.community.exception.BadRequestException;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.repository.CommunityStores.AbuseReportStore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock
    private AbuseReportStore reportRepository;
    @Mock
    private CommunityEventPublisher eventPublisher;

    @InjectMocks
    private ModerationService moderationService;

    @Test
    void reportAbuseSavesReportAndPublishesEventToAuthService() {
        when(reportRepository.save(any(AbuseReport.class))).thenAnswer(inv -> {
            AbuseReport report = inv.getArgument(0);
            report.setId("rep-1");
            return report;
        });
        when(eventPublisher.publishAbuseReported(any())).thenReturn(true);

        AbuseReportResponse response = moderationService.reportAbuse("reporter-1",
                new CreateAbuseReportRequest(ReportTargetType.THREAD, "thr-1", "bad-user-1", "reporter-1", "Spam"));

        assertThat(response.reportId()).isEqualTo("rep-1");
        assertThat(response.status()).isEqualTo(ReportStatus.PENDING);
        assertThat(response.eventPublishedToRabbitMq()).isTrue();
        verify(eventPublisher).publishAbuseReported(any());
    }

    @Test
    void selfReportIsRejected() {
        assertThatThrownBy(() -> moderationService.reportAbuse("usr-1",
                new CreateAbuseReportRequest(ReportTargetType.COMMENT, "cmt-1", "usr-1", "usr-1", "Test")))
                .isInstanceOf(BadRequestException.class);
    }
}
