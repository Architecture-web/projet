package com.skillquest.community.service;

import java.util.List;

import com.skillquest.community.client.AuthClient;
import com.skillquest.community.client.AuthClient.AuthUserSummary;
import com.skillquest.community.client.GamificationClient;
import com.skillquest.community.domain.ProcessedEvent;
import com.skillquest.community.domain.ResourceType;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.dto.CommunityDtos.CreateStudyGroupRequest;
import com.skillquest.community.dto.CommunityDtos.ShareResourceRequest;
import com.skillquest.community.dto.CommunityDtos.SharedResourceDto;
import com.skillquest.community.dto.CommunityDtos.StudyGroupDto;
import com.skillquest.community.dto.CommunityDtos.UpdateSharedResourceRequest;
import com.skillquest.community.dto.CommunityDtos.UpdateStudyGroupRequest;
import com.skillquest.community.exception.ConflictException;
import com.skillquest.community.exception.ForbiddenException;
import com.skillquest.community.exception.ResourceNotFoundException;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.messaging.GroupResourceSharedEvent;
import com.skillquest.community.repository.CommunityStores.ProcessedEventStore;
import com.skillquest.community.repository.CommunityStores.SharedResourceStore;
import com.skillquest.community.repository.CommunityStores.StudyGroupStore;

import org.springframework.stereotype.Service;

/**
 * Gestion des groupes d'étude, ressources partagées et promotion asynchrone des mentors certifiés.
 */
@Service
public class StudyGroupService {

    private final StudyGroupStore groupRepository;
    private final SharedResourceStore resourceRepository;
    private final ProcessedEventStore processedEventRepository;
    private final AuthClient authClient;
    private final GamificationClient gamificationClient;
    private final CommunityEventPublisher eventPublisher;

    public StudyGroupService(
            StudyGroupStore groupRepository,
            SharedResourceStore resourceRepository,
            ProcessedEventStore processedEventRepository,
            AuthClient authClient,
            GamificationClient gamificationClient,
            CommunityEventPublisher eventPublisher) {
        this.groupRepository = groupRepository;
        this.resourceRepository = resourceRepository;
        this.processedEventRepository = processedEventRepository;
        this.authClient = authClient;
        this.gamificationClient = gamificationClient;
        this.eventPublisher = eventPublisher;
    }

    public List<StudyGroupDto> listGroups(String topicTag) {
        List<StudyGroup> groups = (topicTag != null && !topicTag.isBlank())
                ? groupRepository.findByTopicTagIgnoreCaseOrderByCreatedAtDesc(topicTag)
                : groupRepository.findAllByOrderByCreatedAtDesc();
        return groups.stream().map(this::toGroupDto).toList();
    }

    public StudyGroupDto createGroup(String creatorId, CreateStudyGroupRequest request) {
        AuthUserSummary creator = authClient.fetchUserSummary(creatorId, null);
        StudyGroup group = new StudyGroup(
                request.name().trim(),
                request.description().trim(),
                request.topicTag(),
                request.courseId(),
                request.eventId(),
                creator.id(),
                request.isPrivate());
        if (gamificationClient.fetchCertificationSummary(creator.id()).verifiedBadgesCount() > 0) {
            group.promoteMentor(creator.id());
        }
        return toGroupDto(groupRepository.save(group), creator);
    }

    public StudyGroupDto joinGroup(String groupId, String userId) {
        StudyGroup group = findGroupOrThrow(groupId);
        if (!group.joinMember(userId)) {
            throw new ConflictException("L'utilisateur est déjà membre de ce groupe");
        }
        if (gamificationClient.fetchCertificationSummary(userId).verifiedBadgesCount() > 0) {
            group.promoteMentor(userId);
        }
        return toGroupDto(groupRepository.save(group));
    }

    public List<SharedResourceDto> listResources(String groupId) {
        findGroupOrThrow(groupId);
        return resourceRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::toResourceDto)
                .toList();
    }

    public SharedResourceDto shareResource(String groupId, String authorId, ShareResourceRequest request) {
        StudyGroup group = findGroupOrThrow(groupId);
        if (!group.getMemberIds().contains(authorId)) {
            throw new ForbiddenException("Vous devez rejoindre le groupe d'étude avant d'y partager une ressource");
        }
        AuthUserSummary author = authClient.fetchUserSummary(authorId, request.authorName());
        SharedResource resource = new SharedResource(
                groupId,
                author.id(),
                author.fullName(),
                request.title().trim(),
                request.resourceType(),
                request.contentOrUrl().trim(),
                request.tags());
        SharedResource saved = resourceRepository.save(resource);

        eventPublisher.publishResourceShared(GroupResourceSharedEvent.create(
                saved.getId(),
                group.getId(),
                group.getName(),
                author.id(),
                saved.getTitle()));
        return toResourceDto(saved, author);
    }

    public SharedResourceDto likeResource(String resourceId) {
        SharedResource resource = resourceRepository.findById(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable : " + resourceId));
        resource.like();
        return toResourceDto(resourceRepository.save(resource));
    }

    public StudyGroupDto updateGroup(String groupId, UpdateStudyGroupRequest request) {
        StudyGroup group = findGroupOrThrow(groupId);
        group.setName(request.name().trim());
        group.setDescription(request.description().trim());
        if (request.topicTag() != null) {
            group.setTopicTag(request.topicTag());
        }
        if (request.courseId() != null) {
            group.setCourseId(request.courseId());
        }
        if (request.eventId() != null) {
            group.setEventId(request.eventId());
        }
        if (request.isPrivate() != null) {
            group.setPrivate(request.isPrivate());
        }
        return toGroupDto(groupRepository.save(group));
    }

    public void deleteGroup(String groupId) {
        findGroupOrThrow(groupId);
        resourceRepository.deleteByGroupId(groupId);
        groupRepository.deleteById(groupId);
    }

    public List<SharedResourceDto> listAllResources() {
        return resourceRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResourceDto)
                .toList();
    }

    public SharedResourceDto adminCreateResource(String groupId, String authorId, ShareResourceRequest request) {
        StudyGroup group = findGroupOrThrow(groupId);
        AuthUserSummary author = authClient.fetchUserSummary(authorId, request.authorName());
        SharedResource resource = new SharedResource(
                group.getId(),
                author.id(),
                author.fullName(),
                request.title().trim(),
                request.resourceType(),
                request.contentOrUrl().trim(),
                request.tags());
        SharedResource saved = resourceRepository.save(resource);
        eventPublisher.publishResourceShared(GroupResourceSharedEvent.create(
                saved.getId(), group.getId(), group.getName(), author.id(), saved.getTitle()));
        return toResourceDto(saved, author);
    }

    public SharedResourceDto updateResource(String resourceId, UpdateSharedResourceRequest request) {
        SharedResource resource = resourceRepository.findById(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable : " + resourceId));
        resource.setTitle(request.title().trim());
        if (request.resourceType() != null) {
            resource.setResourceType(request.resourceType());
        }
        resource.setContentOrUrl(request.contentOrUrl().trim());
        if (request.tags() != null) {
            resource.setTags(new java.util.ArrayList<>(request.tags()));
        }
        return toResourceDto(resourceRepository.save(resource));
    }

    public void deleteResource(String resourceId) {
        resourceRepository.findById(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable : " + resourceId));
        resourceRepository.deleteById(resourceId);
    }

    /**
     * Traite l'événement asynchrone {@code BadgeUnlockedEvent} de manière idempotente :
     * promeut l'utilisateur comme mentor certifié dans tous ses groupes d'étude.
     */
    public int onBadgeUnlocked(String eventId, String userId, String badgeTitle) {
        if (processedEventRepository.existsById(eventId)) {
            return 0;
        }
        List<StudyGroup> groups = groupRepository.findByMemberIdsContaining(userId);
        int updated = 0;
        for (StudyGroup group : groups) {
            if (group.promoteMentor(userId)) {
                groupRepository.save(group);
                updated++;
            }
        }
        processedEventRepository.save(new ProcessedEvent(eventId, "BADGE_UNLOCKED:" + badgeTitle));
        return updated;
    }

    /**
     * Traite l'événement asynchrone {@code MentorVerifiedEvent} (émis par mentorship-service) de manière idempotente :
     * promeut le mentor validé dans tous ses groupes d'étude.
     */
    public int onMentorVerified(String eventId, String userId, String displayName) {
        if (processedEventRepository.existsById(eventId)) {
            return 0;
        }
        List<StudyGroup> groups = groupRepository.findByMemberIdsContaining(userId);
        int updated = 0;
        for (StudyGroup group : groups) {
            if (group.promoteMentor(userId)) {
                groupRepository.save(group);
                updated++;
            }
        }
        processedEventRepository.save(new ProcessedEvent(eventId, "MENTOR_VERIFIED:" + displayName));
        return updated;
    }

    /**
     * Traite l'événement asynchrone {@code MentorshipSessionCompletedEvent} (émis par mentorship-service) :
     * archive automatiquement le compte-rendu de session en fiche partagée ({@code SUMMARY}) dans le groupe d'étude.
     */
    public boolean onMentorshipSessionCompleted(
            String eventId,
            String studyGroupId,
            String mentorUserId,
            String mentorName,
            String topic,
            String summaryMarkdown) {
        if (processedEventRepository.existsById(eventId)) {
            return false;
        }
        StudyGroup targetGroup = null;
        if (studyGroupId != null && !studyGroupId.isBlank()) {
            targetGroup = groupRepository.findById(studyGroupId).orElse(null);
        }
        if (targetGroup == null) {
            List<StudyGroup> all = groupRepository.findAllByOrderByCreatedAtDesc();
            if (!all.isEmpty()) {
                targetGroup = all.get(0);
            }
        }
        boolean created = false;
        if (targetGroup != null) {
            SharedResource summary = new SharedResource(
                    targetGroup.getId(),
                    mentorUserId,
                    mentorName != null ? mentorName : "Mentor SkillQuest",
                    "[Compte-rendu Mentorat] " + topic,
                    ResourceType.SUMMARY,
                    summaryMarkdown,
                    List.of("Mentorship", "Session-Summary"));
            resourceRepository.save(summary);
            created = true;
        }
        processedEventRepository.save(new ProcessedEvent(eventId, "MENTORSHIP_SESSION_COMPLETED:" + topic));
        return created;
    }

    private StudyGroup findGroupOrThrow(String groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Groupe d'étude introuvable : " + groupId));
    }

    private StudyGroupDto toGroupDto(StudyGroup group) {
        AuthUserSummary creator = authClient.fetchUserSummary(group.getCreatorId(), null);
        return toGroupDto(group, creator);
    }

    private StudyGroupDto toGroupDto(StudyGroup group, AuthUserSummary creator) {
        return new StudyGroupDto(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getTopicTag(),
                group.getCourseId(),
                group.getEventId(),
                group.getCreatorId(),
                creator.fullName(),
                creator.enrichedFromAuthService(),
                group.getMemberIds(),
                group.getCertifiedMentorIds(),
                group.getMemberIds().size(),
                group.isPrivate(),
                group.getCreatedAt());
    }

    private SharedResourceDto toResourceDto(SharedResource resource) {
        AuthUserSummary author = authClient.fetchUserSummary(resource.getAuthorId(), resource.getAuthorName());
        return toResourceDto(resource, author);
    }

    private SharedResourceDto toResourceDto(SharedResource resource, AuthUserSummary author) {
        return new SharedResourceDto(
                resource.getId(),
                resource.getGroupId(),
                resource.getAuthorId(),
                author.fullName(),
                author.avatarUrl(),
                author.enrichedFromAuthService(),
                resource.getTitle(),
                resource.getResourceType(),
                resource.getContentOrUrl(),
                resource.getTags(),
                resource.getLikesCount(),
                resource.getCreatedAt());
    }
}
