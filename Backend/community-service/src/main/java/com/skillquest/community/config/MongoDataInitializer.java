package com.skillquest.community.config;

import java.util.List;

import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.ResourceType;
import com.skillquest.community.domain.SharedResource;
import com.skillquest.community.domain.StudyGroup;
import com.skillquest.community.domain.TargetType;
import com.skillquest.community.domain.ThreadComment;
import com.skillquest.community.repository.ForumThreadRepository;
import com.skillquest.community.repository.SharedResourceRepository;
import com.skillquest.community.repository.StudyGroupRepository;
import com.skillquest.community.repository.ThreadCommentRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Initialise quelques données de démonstration dans MongoDB au premier démarrage si la base est vide.
 */
@Component
@Profile("!demo & !test")
public class MongoDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MongoDataInitializer.class);
    private static final String SARAH_ID = "9823f4a1-7c2a-4a61-b952-000000000001";
    private static final String ANAS_ID = "1029ab42-1111-2222-3333-000000000002";

    private final ForumThreadRepository threadRepo;
    private final ThreadCommentRepository commentRepo;
    private final StudyGroupRepository groupRepo;
    private final SharedResourceRepository resourceRepo;

    public MongoDataInitializer(
            ForumThreadRepository threadRepo,
            ThreadCommentRepository commentRepo,
            StudyGroupRepository groupRepo,
            SharedResourceRepository resourceRepo) {
        this.threadRepo = threadRepo;
        this.commentRepo = commentRepo;
        this.groupRepo = groupRepo;
        this.resourceRepo = resourceRepo;
    }

    @Override
    public void run(String... args) {
        if (threadRepo.count() > 0 || groupRepo.count() > 0) {
            return;
        }
        ForumThread t1 = new ForumThread(
                TargetType.COURSE, "crs_spring_01", SARAH_ID, "Sarah Benali",
                "Comment fonctionne TopicExchange dans RabbitMQ entre nos microservices ?",
                "Je veux comprendre comment Gamification et Community reçoivent les événements sans bloquer l'émetteur.",
                List.of("RabbitMQ", "Spring", "Architecture"));
        t1.setId("thr_demo_1");
        t1.setUpvotesCount(14);
        t1.setRepliesCount(2);
        t1.markResolved("cmt_demo_1");
        threadRepo.save(t1);

        ForumThread t2 = new ForumThread(
                TargetType.EVENT, "evt_webinar_02", ANAS_ID, "Anas Étudiant",
                "Comment modéliser des commentaires imbriqués dans MongoDB ?",
                "Faut-il imbriquer les réponses dans le document du thread ou utiliser un parentCommentId ?",
                List.of("MongoDB", "NoSQL"));
        t2.setId("thr_demo_2");
        t2.setUpvotesCount(7);
        t2.setRepliesCount(1);
        threadRepo.save(t2);

        ThreadComment c1 = new ThreadComment(
                "thr_demo_1", null, ANAS_ID, "Anas Étudiant",
                "L'émetteur publie sur l'exchange 'skillquest.events' avec une routing key (ex: gamification.badge.unlocked), et chaque service écoute sa propre queue durable.");
        c1.setId("cmt_demo_1");
        c1.setScore(9);
        c1.setAccepted(true);
        commentRepo.save(c1);

        ThreadComment c2 = new ThreadComment(
                "thr_demo_1", "cmt_demo_1", SARAH_ID, "Sarah Benali",
                "Super clair merci ! Et grâce à la queue durable, même si un service redémarre, aucun message n'est perdu.");
        c2.setId("cmt_demo_2");
        c2.setScore(4);
        commentRepo.save(c2);

        ThreadComment c3 = new ThreadComment(
                "thr_demo_2", null, SARAH_ID, "Sarah Benali",
                "Avec parentCommentId dans une collection thread_comments indexée sur threadId, les fils restent légers et faciles à paginer.");
        c3.setId("cmt_demo_3");
        c3.setScore(5);
        commentRepo.save(c3);

        StudyGroup g1 = new StudyGroup(
                "Entraide Spring Boot & Microservices",
                "Groupe collaboratif sur Spring Cloud, Eureka, API Gateway et communication REST/RabbitMQ.",
                "Spring", "crs_spring_01", null, SARAH_ID, false);
        g1.setId("grp_demo_1");
        g1.joinMember(ANAS_ID);
        g1.promoteMentor(ANAS_ID);
        groupRepo.save(g1);

        StudyGroup g2 = new StudyGroup(
                "Préparation Architecture NoSQL & MongoDB",
                "Partage de schémas de documents, indexation et bonnes pratiques MongoDB pour SkillQuest.",
                "MongoDB", "crs_mongo_02", "evt_webinar_02", ANAS_ID, false);
        g2.setId("grp_demo_2");
        groupRepo.save(g2);

        SharedResource r1 = new SharedResource(
                "grp_demo_1", SARAH_ID, "Sarah Benali",
                "Fiche mémo : Synchrone REST vs Asynchrone RabbitMQ",
                ResourceType.SUMMARY,
                "Synchrone (RestClient) pour les données immédiates (ex: profil auteur). Asynchrone (RabbitMQ TopicExchange) pour découpler les événements métiers.",
                List.of("RabbitMQ", "AWD"));
        r1.setId("res_demo_1");
        r1.setLikesCount(11);
        resourceRepo.save(r1);

        SharedResource r2 = new SharedResource(
                "grp_demo_2", ANAS_ID, "Anas Étudiant",
                "Modélisation MongoDB pour Forums & Groupes",
                ResourceType.NOTE,
                "Collection forum_threads + thread_comments indexée sur threadId, study_groups avec ensembles memberIds et certifiedMentorIds.",
                List.of("MongoDB", "Design"));
        r2.setId("res_demo_2");
        r2.setLikesCount(8);
        resourceRepo.save(r2);

        log.info("[MongoDB] Données initiales SkillQuest Community insérées (2 fils, 2 groupes, 2 ressources).");
    }
}
