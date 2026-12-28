package com.skillquest.community.repository;

import java.util.List;
import java.util.Optional;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ProcessedEvent;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.domain.ThreadComment;
import com.skillquest.community.repository.CommunityStores.AbuseReportStore;
import com.skillquest.community.repository.CommunityStores.ForumThreadStore;
import com.skillquest.community.repository.CommunityStores.ProcessedEventStore;
import com.skillquest.community.repository.CommunityStores.SharedResourceStore;
import com.skillquest.community.repository.CommunityStores.StudyGroupStore;
import com.skillquest.community.repository.CommunityStores.ThreadCommentStore;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Adaptateurs MongoDB actifs dans tous les profils sauf {@code demo}. */
@Configuration
@Profile("!demo")
public class MongoStoreConfig {

    @Bean
    ForumThreadStore mongoForumThreadStore(ForumThreadRepository repo) {
        return new ForumThreadStore() {
            @Override public ForumThread save(ForumThread thread) { return repo.save(thread); }
            @Override public Optional<ForumThread> findById(String id) { return repo.findById(id); }
            @Override public void deleteById(String id) { repo.deleteById(id); }
            @Override public List<ForumThread> findByTargetIdOrderByCreatedAtDesc(String targetId) { return repo.findByTargetIdOrderByCreatedAtDesc(targetId); }
            @Override public List<ForumThread> findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(String tag) { return repo.findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(tag); }
            @Override public List<ForumThread> findAllByOrderByCreatedAtDesc() { return repo.findAllByOrderByCreatedAtDesc(); }
        };
    }

    @Bean
    ThreadCommentStore mongoThreadCommentStore(ThreadCommentRepository repo) {
        return new ThreadCommentStore() {
            @Override public ThreadComment save(ThreadComment comment) { return repo.save(comment); }
            @Override public Optional<ThreadComment> findById(String id) { return repo.findById(id); }
            @Override public void deleteById(String id) { repo.deleteById(id); }
            @Override public void deleteByThreadId(String threadId) { repo.deleteByThreadId(threadId); }
            @Override public List<ThreadComment> findByThreadIdOrderByCreatedAtAsc(String threadId) { return repo.findByThreadIdOrderByCreatedAtAsc(threadId); }
            @Override public List<ThreadComment> findAllByOrderByCreatedAtDesc() { return repo.findAllByOrderByCreatedAtDesc(); }
        };
    }

    @Bean
    StudyGroupStore mongoStudyGroupStore(StudyGroupRepository repo) {
        return new StudyGroupStore() {
            @Override public StudyGroup save(StudyGroup group) { return repo.save(group); }
            @Override public Optional<StudyGroup> findById(String id) { return repo.findById(id); }
            @Override public void deleteById(String id) { repo.deleteById(id); }
            @Override public List<StudyGroup> findByMemberIdsContaining(String userId) { return repo.findByMemberIdsContaining(userId); }
            @Override public List<StudyGroup> findByTopicTagIgnoreCaseOrderByCreatedAtDesc(String topicTag) { return repo.findByTopicTagIgnoreCaseOrderByCreatedAtDesc(topicTag); }
            @Override public List<StudyGroup> findAllByOrderByCreatedAtDesc() { return repo.findAllByOrderByCreatedAtDesc(); }
        };
    }

    @Bean
    SharedResourceStore mongoSharedResourceStore(SharedResourceRepository repo) {
        return new SharedResourceStore() {
            @Override public SharedResource save(SharedResource resource) { return repo.save(resource); }
            @Override public Optional<SharedResource> findById(String id) { return repo.findById(id); }
            @Override public void deleteById(String id) { repo.deleteById(id); }
            @Override public void deleteByGroupId(String groupId) { repo.deleteByGroupId(groupId); }
            @Override public List<SharedResource> findByGroupIdOrderByCreatedAtDesc(String groupId) { return repo.findByGroupIdOrderByCreatedAtDesc(groupId); }
            @Override public List<SharedResource> findAllByOrderByCreatedAtDesc() { return repo.findAllByOrderByCreatedAtDesc(); }
        };
    }

    @Bean
    AbuseReportStore mongoAbuseReportStore(AbuseReportRepository repo) {
        return new AbuseReportStore() {
            @Override public AbuseReport save(AbuseReport report) { return repo.save(report); }
            @Override public Optional<AbuseReport> findById(String id) { return repo.findById(id); }
            @Override public void deleteById(String id) { repo.deleteById(id); }
            @Override public List<AbuseReport> findAllByOrderByReportedAtDesc() { return repo.findAllByOrderByReportedAtDesc(); }
        };
    }

    @Bean
    ProcessedEventStore mongoProcessedEventStore(ProcessedEventRepository repo) {
        return new ProcessedEventStore() {
            @Override public boolean existsById(String eventId) { return repo.existsById(eventId); }
            @Override public ProcessedEvent save(ProcessedEvent event) { return repo.save(event); }
        };
    }
}
