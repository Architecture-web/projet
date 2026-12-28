package com.skillquest.community.repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.skillquest.community.domain.AbuseReport;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ProcessedEvent;
import com.skillquest.community.domain.ResourceType;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.domain.TargetType;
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

/**
 * Stockage en mémoire activé uniquement avec {@code --spring.profiles.active=demo}
 * pour tester et démontrer le service sans Docker/MongoDB local.
 */
@Configuration
@Profile("demo")
public class DemoStoreConfig {

    private static final String SARAH_ID = "9823f4a1-7c2a-4a61-b952-000000000001";
    private static final String ANAS_ID = "1029ab42-1111-2222-3333-000000000002";

    @Bean
    ForumThreadStore demoForumThreadStore() {
        Map<String, ForumThread> store = new ConcurrentHashMap<>();

        ForumThread t1 = new ForumThread(
                TargetType.COURSE,
                "crs_spring_01",
                SARAH_ID,
                "Sarah Benali",
                "Comment fonctionne TopicExchange dans RabbitMQ entre nos microservices ?",
                "Je veux comprendre comment Gamification et Community reçoivent les événements sans bloquer l'émetteur.",
                List.of("RabbitMQ", "Spring", "Architecture"));
        t1.setId("thr_demo_1");
        t1.setUpvotesCount(14);
        t1.setRepliesCount(2);
        t1.markResolved("cmt_demo_1");
        store.put(t1.getId(), t1);

        ForumThread t2 = new ForumThread(
                TargetType.EVENT,
                "evt_webinar_02",
                ANAS_ID,
                "Anas Étudiant",
                "Comment modéliser des commentaires imbriqués dans MongoDB ?",
                "Faut-il imbriquer les réponses dans le document du thread ou utiliser un parentCommentId ?",
                List.of("MongoDB", "NoSQL"));
        t2.setId("thr_demo_2");
        t2.setUpvotesCount(7);
        t2.setRepliesCount(1);
        store.put(t2.getId(), t2);

        return new ForumThreadStore() {
            @Override
            public ForumThread save(ForumThread thread) {
                if (thread.getId() == null || thread.getId().isBlank()) {
                    thread.setId("thr_" + UUID.randomUUID().toString().substring(0, 8));
                }
                store.put(thread.getId(), thread);
                return thread;
            }

            @Override public Optional<ForumThread> findById(String id) { return Optional.ofNullable(store.get(id)); }
            @Override public void deleteById(String id) { store.remove(id); }

            @Override
            public List<ForumThread> findByTargetIdOrderByCreatedAtDesc(String targetId) {
                return store.values().stream()
                        .filter(t -> targetId.equals(t.getTargetId()))
                        .sorted(Comparator.comparing(ForumThread::getCreatedAt).reversed())
                        .toList();
            }

            @Override
            public List<ForumThread> findByTagsContainingIgnoreCaseOrderByCreatedAtDesc(String tag) {
                return store.values().stream()
                        .filter(t -> t.getTags().stream().anyMatch(x -> x.equalsIgnoreCase(tag)))
                        .sorted(Comparator.comparing(ForumThread::getCreatedAt).reversed())
                        .toList();
            }

            @Override
            public List<ForumThread> findAllByOrderByCreatedAtDesc() {
                return store.values().stream()
                        .sorted(Comparator.comparing(ForumThread::getCreatedAt).reversed())
                        .toList();
            }
        };
    }

    @Bean
    ThreadCommentStore demoThreadCommentStore() {
        Map<String, ThreadComment> store = new ConcurrentHashMap<>();

        ThreadComment c1 = new ThreadComment(
                "thr_demo_1",
                null,
                ANAS_ID,
                "Anas Étudiant",
                "L'émetteur publie sur l'exchange 'skillquest.events' avec une routing key (ex: gamification.badge.unlocked), et chaque service écoute sa propre queue durable.");
        c1.setId("cmt_demo_1");
        c1.setScore(9);
        c1.setAccepted(true);
        store.put(c1.getId(), c1);

        ThreadComment c2 = new ThreadComment(
                "thr_demo_1",
                "cmt_demo_1",
                SARAH_ID,
                "Sarah Benali",
                "Super clair merci ! Et grâce à la queue durable, même si un service redémarre, aucun message n'est perdu.");
        c2.setId("cmt_demo_2");
        c2.setScore(4);
        store.put(c2.getId(), c2);

        ThreadComment c3 = new ThreadComment(
                "thr_demo_2",
                null,
                SARAH_ID,
                "Sarah Benali",
                "Avec parentCommentId dans une collection thread_comments indexée sur threadId, les fils restent légers et faciles à paginer.");
        c3.setId("cmt_demo_3");
        c3.setScore(5);
        store.put(c3.getId(), c3);

        return new ThreadCommentStore() {
            @Override
            public ThreadComment save(ThreadComment comment) {
                if (comment.getId() == null || comment.getId().isBlank()) {
                    comment.setId("cmt_" + UUID.randomUUID().toString().substring(0, 8));
                }
                store.put(comment.getId(), comment);
                return comment;
            }

            @Override public Optional<ThreadComment> findById(String id) { return Optional.ofNullable(store.get(id)); }
            @Override public void deleteById(String id) { store.remove(id); }
            @Override public void deleteByThreadId(String threadId) { store.values().removeIf(c -> threadId.equals(c.getThreadId())); }

            @Override
            public List<ThreadComment> findByThreadIdOrderByCreatedAtAsc(String threadId) {
                return store.values().stream()
                        .filter(c -> threadId.equals(c.getThreadId()))
                        .sorted(Comparator.comparing(ThreadComment::getCreatedAt))
                        .toList();
            }

            @Override
            public List<ThreadComment> findAllByOrderByCreatedAtDesc() {
                return store.values().stream()
                        .sorted(Comparator.comparing(ThreadComment::getCreatedAt).reversed())
                        .toList();
            }
        };
    }

    @Bean
    StudyGroupStore demoStudyGroupStore() {
        Map<String, StudyGroup> store = new ConcurrentHashMap<>();

        StudyGroup g1 = new StudyGroup(
                "Entraide Spring Boot & Microservices",
                "Groupe collaboratif sur Spring Cloud, Eureka, API Gateway et communication REST/RabbitMQ.",
                "Spring",
                "crs_spring_01",
                null,
                SARAH_ID,
                false);
        g1.setId("grp_demo_1");
        g1.joinMember(ANAS_ID);
        g1.promoteMentor(ANAS_ID);
        store.put(g1.getId(), g1);

        StudyGroup g2 = new StudyGroup(
                "Préparation Architecture NoSQL & MongoDB",
                "Partage de schémas de documents, indexation et bonnes pratiques MongoDB pour SkillQuest.",
                "MongoDB",
                "crs_mongo_02",
                "evt_webinar_02",
                ANAS_ID,
                false);
        g2.setId("grp_demo_2");
        store.put(g2.getId(), g2);

        return new StudyGroupStore() {
            @Override
            public StudyGroup save(StudyGroup group) {
                if (group.getId() == null || group.getId().isBlank()) {
                    group.setId("grp_" + UUID.randomUUID().toString().substring(0, 8));
                }
                store.put(group.getId(), group);
                return group;
            }

            @Override public Optional<StudyGroup> findById(String id) { return Optional.ofNullable(store.get(id)); }
            @Override public void deleteById(String id) { store.remove(id); }

            @Override
            public List<StudyGroup> findByMemberIdsContaining(String userId) {
                return store.values().stream()
                        .filter(g -> g.getMemberIds().contains(userId))
                        .toList();
            }

            @Override
            public List<StudyGroup> findByTopicTagIgnoreCaseOrderByCreatedAtDesc(String topicTag) {
                return store.values().stream()
                        .filter(g -> topicTag.equalsIgnoreCase(g.getTopicTag()))
                        .sorted(Comparator.comparing(StudyGroup::getCreatedAt).reversed())
                        .toList();
            }

            @Override
            public List<StudyGroup> findAllByOrderByCreatedAtDesc() {
                return store.values().stream()
                        .sorted(Comparator.comparing(StudyGroup::getCreatedAt).reversed())
                        .toList();
            }
        };
    }

    @Bean
    SharedResourceStore demoSharedResourceStore() {
        Map<String, SharedResource> store = new ConcurrentHashMap<>();

        SharedResource r1 = new SharedResource(
                "grp_demo_1",
                SARAH_ID,
                "Sarah Benali",
                "Fiche mémo : Synchrone REST vs Asynchrone RabbitMQ",
                ResourceType.SUMMARY,
                "Synchrone (RestClient) pour les données immédiates (ex: profil auteur). Asynchrone (RabbitMQ TopicExchange) pour découpler les événements métiers.",
                List.of("RabbitMQ", "AWD"));
        r1.setId("res_demo_1");
        r1.setLikesCount(11);
        store.put(r1.getId(), r1);

        SharedResource r2 = new SharedResource(
                "grp_demo_2",
                ANAS_ID,
                "Anas Étudiant",
                "Modélisation MongoDB pour Forums & Groupes",
                ResourceType.NOTE,
                "Collection forum_threads + thread_comments indexée sur threadId, study_groups avec ensembles memberIds et certifiedMentorIds.",
                List.of("MongoDB", "Design"));
        r2.setId("res_demo_2");
        r2.setLikesCount(8);
        store.put(r2.getId(), r2);

        return new SharedResourceStore() {
            @Override
            public SharedResource save(SharedResource resource) {
                if (resource.getId() == null || resource.getId().isBlank()) {
                    resource.setId("res_" + UUID.randomUUID().toString().substring(0, 8));
                }
                store.put(resource.getId(), resource);
                return resource;
            }

            @Override public Optional<SharedResource> findById(String id) { return Optional.ofNullable(store.get(id)); }
            @Override public void deleteById(String id) { store.remove(id); }
            @Override public void deleteByGroupId(String groupId) { store.values().removeIf(r -> groupId.equals(r.getGroupId())); }

            @Override
            public List<SharedResource> findByGroupIdOrderByCreatedAtDesc(String groupId) {
                return store.values().stream()
                        .filter(r -> groupId.equals(r.getGroupId()))
                        .sorted(Comparator.comparing(SharedResource::getCreatedAt).reversed())
                        .toList();
            }

            @Override
            public List<SharedResource> findAllByOrderByCreatedAtDesc() {
                return store.values().stream()
                        .sorted(Comparator.comparing(SharedResource::getCreatedAt).reversed())
                        .toList();
            }
        };
    }

    @Bean
    AbuseReportStore demoAbuseReportStore() {
        Map<String, AbuseReport> store = new ConcurrentHashMap<>();
        return new AbuseReportStore() {
            @Override
            public AbuseReport save(AbuseReport report) {
                if (report.getId() == null || report.getId().isBlank()) {
                    report.setId("rep_" + UUID.randomUUID().toString().substring(0, 8));
                }
                store.put(report.getId(), report);
                return report;
            }

            @Override
            public Optional<AbuseReport> findById(String id) {
                return Optional.ofNullable(store.get(id));
            }

            @Override
            public void deleteById(String id) {
                store.remove(id);
            }

            @Override
            public List<AbuseReport> findAllByOrderByReportedAtDesc() {
                return store.values().stream()
                        .sorted(Comparator.comparing(AbuseReport::getReportedAt).reversed())
                        .toList();
            }
        };
    }

    @Bean
    ProcessedEventStore demoProcessedEventStore() {
        Map<String, ProcessedEvent> store = new ConcurrentHashMap<>();
        return new ProcessedEventStore() {
            @Override public boolean existsById(String eventId) { return store.containsKey(eventId); }
            @Override public ProcessedEvent save(ProcessedEvent event) { store.put(event.getEventId(), event); return event; }
        };
    }
}
