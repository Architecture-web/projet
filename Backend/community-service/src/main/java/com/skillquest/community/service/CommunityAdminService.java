package com.skillquest.community.service;

import java.util.List;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ReportStatus;
import com.skillquest.community.dto.CommunityDtos.CommunityAdminOverviewDto;
import com.skillquest.community.repository.CommunityStores.AbuseReportStore;
import com.skillquest.community.repository.CommunityStores.ForumThreadStore;
import com.skillquest.community.repository.CommunityStores.SharedResourceStore;
import com.skillquest.community.repository.CommunityStores.StudyGroupStore;
import com.skillquest.community.repository.CommunityStores.ThreadCommentStore;

import org.springframework.stereotype.Service;

/**
 * Agrégation des KPIs du backoffice administrateur pour community-service.
 */
@Service
public class CommunityAdminService {

    private final ForumThreadStore threadStore;
    private final ThreadCommentStore commentStore;
    private final StudyGroupStore groupStore;
    private final SharedResourceStore resourceStore;
    private final AbuseReportStore reportStore;

    public CommunityAdminService(
            ForumThreadStore threadStore,
            ThreadCommentStore commentStore,
            StudyGroupStore groupStore,
            SharedResourceStore resourceStore,
            AbuseReportStore reportStore) {
        this.threadStore = threadStore;
        this.commentStore = commentStore;
        this.groupStore = groupStore;
        this.resourceStore = resourceStore;
        this.reportStore = reportStore;
    }

    public CommunityAdminOverviewDto getOverview() {
        List<ForumThread> threads = threadStore.findAllByOrderByCreatedAtDesc();
        long resolved = threads.stream().filter(ForumThread::isResolved).count();
        long comments = commentStore.findAllByOrderByCreatedAtDesc().size();
        long groups = groupStore.findAllByOrderByCreatedAtDesc().size();
        long resources = resourceStore.findAllByOrderByCreatedAtDesc().size();
        List<AbuseReport> reports = reportStore.findAllByOrderByReportedAtDesc();
        long pendingReports = reports.stream().filter(r -> r.getStatus() == ReportStatus.PENDING).count();
        return new CommunityAdminOverviewDto(
                threads.size(), resolved, comments, groups, resources, pendingReports, reports.size());
    }
}
