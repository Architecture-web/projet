package com.skillquest.community.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.skillquest.community.client.AuthClient;
import com.skillquest.community.client.AuthClient.AuthUserSummary;
import com.skillquest.community.client.GamificationClient;
import com.skillquest.community.client.GamificationClient.CertificationSummary;
import com.skillquest.community.domain.ProcessedEvent;
import com.skillquest.community.domain.ResourceType;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.dto.CommunityDtos.CreateStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.ShareResourceRequest;
import com.skillquest.community.exception.ForbiddenException;
import com.skillquest.community.messaging.BadgeUnlockedEvent;
import com.skillquest.community.messaging.BadgeUnlockedListener;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.repository.CommunityStores.ProcessedEventStore;
import com.skillquest.community.repository.CommunityStores.SharedResourceStore;
import com.skillquest.community.repository.CommunityStores.StudyGroupStore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudyGroupServiceTest {

    @Mock
    private StudyGroupStore groupRepository;
    @Mock
    private SharedResourceStore resourceRepository;
    @Mock
    private ProcessedEventStore processedEventRepository;
    @Mock
    private AuthClient authClient;
    @Mock
    private GamificationClient gamificationClient;
    @Mock
    private CommunityEventPublisher eventPublisher;

    @InjectMocks
    private StudyGroupService studyGroupService;

    @Test
    void badgeUnlockedEventPromotesMemberToMentorIdempotently() {
        UUID userId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        StudyGroup group = new StudyGroup("Groupe Spring", "Entraide Java", "Spring", "crs-1", null, userId.toString(), false);
        group.setId("grp-1");

        when(processedEventRepository.existsById(eventId.toString())).thenReturn(false).thenReturn(true);
        when(groupRepository.findByMemberIdsContaining(userId.toString())).thenReturn(List.of(group));

        BadgeUnlockedListener listener = new BadgeUnlockedListener(studyGroupService);
        BadgeUnlockedEvent event = new BadgeUnlockedEvent(
                eventId, userId, 1L, "FIRST_STEPS", "Premiers pas", 50, java.time.Instant.now());

        listener.onBadgeUnlocked(event);
        assertThat(group.getCertifiedMentorIds()).contains(userId.toString());
        verify(groupRepository).save(group);
        verify(processedEventRepository).save(any(ProcessedEvent.class));

        // Second delivery of same eventId must be ignored (idempotence)
        int secondRun = studyGroupService.onBadgeUnlocked(eventId.toString(), userId.toString(), "Premiers pas");
        assertThat(secondRun).isZero();
    }

    @Test
    void shareResourceRequiresGroupMembershipAndPublishesEvent() {
        StudyGroup group = new StudyGroup("Groupe MongoDB", "Fiches NoSQL", "MongoDB", null, null, "creator-1", false);
        group.setId("grp-2");
        when(groupRepository.findById("grp-2")).thenReturn(Optional.of(group));

        assertThatThrownBy(() -> studyGroupService.shareResource("grp-2", "outsider-1",
                new ShareResourceRequest("outsider-1", null, "Fiche", ResourceType.NOTE, "Contenu", List.of())))
                .isInstanceOf(ForbiddenException.class);
        verify(eventPublisher, never()).publishResourceShared(any());

        when(authClient.fetchUserSummary("creator-1", null))
                .thenReturn(new AuthUserSummary("creator-1", "Anas", null, Set.of(), true, true));
        when(resourceRepository.save(any(SharedResource.class))).thenAnswer(inv -> {
            SharedResource r = inv.getArgument(0);
            r.setId("res-1");
            return r;
        });

        var dto = studyGroupService.shareResource("grp-2", "creator-1",
                new ShareResourceRequest("creator-1", null, "Résumé Mongo", ResourceType.SUMMARY, "Indexation & documents", List.of("Mongo")));
        assertThat(dto.id()).isEqualTo("res-1");
        verify(eventPublisher).publishResourceShared(any());
    }

    @Test
    void createGroupChecksOptionalGamificationCertification() {
        when(authClient.fetchUserSummary("usr-1", null))
                .thenReturn(new AuthUserSummary("usr-1", "Anas", null, Set.of(), true, true));
        when(gamificationClient.fetchCertificationSummary("usr-1"))
                .thenReturn(new CertificationSummary(300, 2, true));
        when(groupRepository.save(any(StudyGroup.class))).thenAnswer(inv -> {
            StudyGroup g = inv.getArgument(0);
            g.setId("grp-9");
            return g;
        });

        var created = studyGroupService.createGroup("usr-1",
                new CreateStudyGroupRequest("Groupe Java", "Revision", "Java", "crs-1", null, "usr-1", false));
        assertThat(created.certifiedMentorIds()).contains("usr-1");
    }

    @Test
    void mentorshipSessionCompletedEventCreatesSummaryResourceIdempotently() {
        StudyGroup group = new StudyGroup("Groupe Spring", "Entraide", "Spring", "crs-1", null, "usr-1", false);
        group.setId("grp-1");
        when(processedEventRepository.existsById("evt-sess-1")).thenReturn(false).thenReturn(true);
        when(groupRepository.findById("grp-1")).thenReturn(Optional.of(group));

        boolean first = studyGroupService.onMentorshipSessionCompleted(
                "evt-sess-1", "grp-1", "mentor-1", "Anas", "RabbitMQ TopicExchange", "Résumé complet de la session");
        boolean second = studyGroupService.onMentorshipSessionCompleted(
                "evt-sess-1", "grp-1", "mentor-1", "Anas", "RabbitMQ TopicExchange", "Résumé complet de la session");

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        verify(resourceRepository).save(any(SharedResource.class));
        verify(processedEventRepository).save(any(ProcessedEvent.class));
    }
}
