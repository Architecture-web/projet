package com.skillquest.community.service;

import java.util.List;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.domain.ThreadComment;
import com.skillquest.community.dto.CommunityDtos.UserCommunityStatsDto;
import com.skillquest.community.repository.CommunityStores.AbuseReportStore;
import com.skillquest.community.repository.CommunityStores.ForumThreadStore;
import com.skillquest.community.repository.CommunityStores.SharedResourceStore;
import com.skillquest.community.repository.CommunityStores.StudyGroupStore;
import com.skillquest.community.repository.CommunityStores.ThreadCommentStore;

import org.springframework.stereotype.Service;

/**
 * Agrège les statistiques de contribution communautaire d'un membre.
 * Utilisé en REST synchrone par {@code mentorship-service} pour évaluer l'éligibilité mentor.
 */
@Service
public class CommunityStatsService {

    private final ForumThreadStore threadStore;
    private final ThreadCommentStore commentStore;
    private final StudyGroupStore groupStore;
    private final SharedResourceStore resourceStore;
    private final AbuseReportStore reportStore;

    public CommunityStatsService(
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

    public UserCommunityStatsDto computeUserStats(String userId) {
        List<ForumThread> allThreads = threadStore.findAllByOrderByCreatedAtDesc();
        int threadsCount = 0;
        int totalUpvotes = 0;
        int commentsCount = 0;
        int acceptedSolutionsCount = 0;

        for (ForumThread t : allThreads) {
            if (userId.equals(t.getAuthorId())) {
                threadsCount++;
                totalUpvotes += t.getUpvotesCount();
            }
            for (ThreadComment c : commentStore.findByThreadIdOrderByCreatedAtAsc(t.getId())) {
                if (userId.equals(c.getAuthorId())) {
                    commentsCount++;
                    totalUpvotes += Math.max(0, c.getScore());
                    if (c.isAccepted()) {
                        acceptedSolutionsCount++;
                    }
                }
            }
        }

        int sharedResourcesCount = 0;
        for (StudyGroup g : groupStore.findAllByOrderByCreatedAtDesc()) {
            for (SharedResource r : resourceStore.findByGroupIdOrderByCreatedAtDesc(g.getId())) {
                if (userId.equals(r.getAuthorId())) {
                    sharedResourcesCount++;
                    totalUpvotes += r.getLikesCount();
                }
            }
        }

        int abuseReportsAgainst = (int) reportStore.findAllByOrderByReportedAtDesc().stream()
                .filter(AbuseReport.class::isInstance)
                .filter(r -> userId.equals(r.getTargetUserId()))
                .count();

        int reputationScore = (acceptedSolutionsCount * 20)
                + (totalUpvotes * 3)
                + (sharedResourcesCount * 10)
                + (threadsCount * 5);

        boolean eligible = abuseReportsAgainst == 0 && (reputationScore >= 20 || acceptedSolutionsCount >= 1);

        return new UserCommunityStatsDto(
                userId,
                threadsCount,
                commentsCount,
                acceptedSolutionsCount,
                totalUpvotes,
                sharedResourcesCount,
                abuseReportsAgainst,
                reputationScore,
                eligible);
    }
}
