package com.skillquest.mentorship.config;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.skillquest.mentorship.domain.AvailabilitySlot;
import com.skillquest.mentorship.domain.MentorProfile;
import com.skillquest.mentorship.domain.MentorStatus;
import com.skillquest.mentorship.repository.AvailabilitySlotRepository;
import com.skillquest.mentorship.repository.MentorProfileRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Initialise des mentors et créneaux cohérents avec les identifiants de démo de community-service.
 */
@Component
@Profile("!test")
public class MentorshipDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MentorshipDataInitializer.class);
    private static final String ANAS_ID = "1029ab42-1111-2222-3333-000000000002";
    private static final String YASSINE_ID = "3045cd89-4444-5555-6666-000000000003";

    private final MentorProfileRepository mentorRepo;
    private final AvailabilitySlotRepository slotRepo;

    public MentorshipDataInitializer(MentorProfileRepository mentorRepo, AvailabilitySlotRepository slotRepo) {
        this.mentorRepo = mentorRepo;
        this.slotRepo = slotRepo;
    }

    @Override
    public void run(String... args) {
        if (mentorRepo.count() > 0) {
            return;
        }
        MentorProfile anas = new MentorProfile(
                ANAS_ID,
                "Anas Étudiant",
                "https://api.dicebear.com/9.x/initials/svg?seed=Anas",
                "Mentor certifié Architecture Microservices, Spring Boot, RabbitMQ et modélisation MongoDB/PostgreSQL.",
                List.of("Spring Boot", "RabbitMQ", "MongoDB", "Microservices"),
                MentorStatus.VERIFIED,
                65,
                3);
        anas.recordCompletedSession(5);
        anas.recordCompletedSession(5);
        mentorRepo.save(anas);

        MentorProfile yassine = new MentorProfile(
                YASSINE_ID,
                "Yassine Ben Amor",
                "https://api.dicebear.com/9.x/initials/svg?seed=Yassine",
                "Accompagnement sur Spring Data JPA, transactions ACID et tests d'intégration.",
                List.of("PostgreSQL", "JPA", "Java 17"),
                MentorStatus.VERIFIED,
                40,
                2);
        yassine.recordCompletedSession(4);
        mentorRepo.save(yassine);

        Instant tomorrow = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        slotRepo.save(new AvailabilitySlot(
                anas.getId(), ANAS_ID,
                "Coaching RabbitMQ & Communication Asynchrone",
                tomorrow, tomorrow.plus(1, ChronoUnit.HOURS)));
        slotRepo.save(new AvailabilitySlot(
                anas.getId(), ANAS_ID,
                "Revue d'Architecture Microservices & Eureka/Gateway",
                tomorrow.plus(2, ChronoUnit.HOURS), tomorrow.plus(3, ChronoUnit.HOURS)));
        slotRepo.save(new AvailabilitySlot(
                yassine.getId(), YASSINE_ID,
                "Verrouillage Pessimiste & Transactions PostgreSQL",
                tomorrow.plus(4, ChronoUnit.HOURS), tomorrow.plus(5, ChronoUnit.HOURS)));

        log.info("[Mentorship] Données initiales insérées (2 mentors vérifiés, 3 créneaux OPEN).");
    }
}
