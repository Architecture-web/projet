package com.skillquest.community.repository;

import java.util.List;
import java.util.Optional;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ProcessedEvent;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.domain.ThreadComment;

/**
 * Contrats de persistance découplés permettant d'utiliser MongoDB par défaut (@Profile("!demo"))
 * ou un stockage en mémoire (@Profile("demo")) si Docker/MongoDB n'est pas disponible localement.
 */
public final class CommunityStores {

    private CommunityStores() {
    }

    public interface ForumThreadStore {
        ForumThread save(ForumThread thread);
        Optional<ForumThread> findById(String id);
        void deleteById(String id);
        List<ForumThread> findByTargetIdOrderByCreatedAtDesc(String targetId);
        List<ForumThread> findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(String tag);
        List<ForumThread> findAllByOrderByCreatedAtDesc();
    }

    public interface ThreadCommentStore {
        ThreadComment save(ThreadComment comment);
        Optional<ThreadComment> findById(String id);
        void deleteById(String id);
        void deleteByThreadId(String threadId);
        List<ThreadComment> findByThreadIdOrderByCreatedAtAsc(String threadId);
        List<ThreadComment> findAllByOrderByCreatedAtDesc();
    }

    public interface StudyGroupStore {
        StudyGroup save(StudyGroup group);
        Optional<StudyGroup> findById(String id);
        void deleteById(String id);
        List<StudyGroup> findByMemberIdsContaining(String userId);
        List<StudyGroup> findByTopicTagIgnoreCaseOrderByCreatedAtDesc(String topicTag);
        List<StudyGroup> findAllByOrderByCreatedAtDesc();
    }

    public interface SharedResourceStore {
        SharedResource save(SharedResource resource);
        Optional<SharedResource> findById(String id);
        void deleteById(String id);
        void deleteByGroupId(String groupId);
        List<SharedResource> findByGroupIdOrderByCreatedAtDesc(String groupId);
        List<SharedResource> findAllByOrderByCreatedAtDesc();
    }

    public interface AbuseReportStore {
        AbuseReport save(AbuseReport report);
        Optional<AbuseReport> findById(String id);
        void deleteById(String id);
        List<AbuseReport> findAllByOrderByReportedAtDesc();
    }

    public interface ProcessedEventStore {
        boolean existsById(String eventId);
        ProcessedEvent save(ProcessedEvent event);
    }
}
