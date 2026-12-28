# Mentorship & Study Sessions Service (Service 2 – Étudiant 6)

## 1. Présentation du Service
Deuxième microservice de l'Étudiant 6 (Anas), complémentaire à `community-service` (après passage de `notification-service` en service commun à toute l'équipe). Il gère le **mentorat technique**, les **créneaux de coaching** et les **sessions d'entraide notées** avec persistance polyglotte (**PostgreSQL 15** face à **MongoDB** dans `community-service`).

- **Technologie :** Spring Boot 3.4 / Java 17 (Spring Web, Spring Data JPA, Spring AMQP, Spring Security JWT, Eureka Client)
- **Port local :** `8089`
- **Base de données dédiée :** **PostgreSQL 15** (`skillquest_mentorship`, serveur PostgreSQL commun port `5432`)
- **Justification ACID :** Garantit l'absence de double réservation d'un créneau grâce au verrouillage pessimiste (`SELECT ... FOR UPDATE`) et la fiabilité du calcul des notes moyennes.

## 2. Interactions Inter-Services (Synchrones REST & Asynchrones RabbitMQ)

### Communications Synchrones (REST)
- **Émise vers `community-service` (`8086`) :** `GET /api/community/users/{userId}/stats` lors d'une candidature mentor (`POST /api/mentorship/mentors/apply`) pour vérifier la réputation communautaire, les réponses acceptées et l'absence de signalements d'abus.
- **Émise vers `auth-service` (`8081`) :** `GET /api/auth/users/{userId}/summary` pour enrichir nom et avatar.
- **Exposée à `community-service` :** `GET /api/mentorship/mentors/{userId}/status` pour afficher le badge *Mentor Vérifié* et la note moyenne sur les discussions du forum.

### Communications Asynchrones (RabbitMQ — Exchange `skillquest.events`)
- **Événements publiés :**
  1. `MentorVerifiedEvent` (`mentorship.mentor.verified`) → consommé par `community-service` pour promouvoir le mentor dans ses groupes d'étude.
  2. `MentorshipSessionBookedEvent` (`mentorship.session.booked`).
  3. `MentorshipSessionCompletedEvent` (`mentorship.session.completed`) → consommé par `community-service` pour publier automatiquement le résumé de session en ressource partagée (`SharedResource`).
- **Événements consommés (queues durables + DLQ + idempotence `processed_events`) :**
  1. `HelpfulCommentVotedEvent` (`community.comment.upvoted`) → +5 points de réputation communautaire.
  2. `SolutionAcceptedEvent` (`community.solution.accepted`) → +20 points et auto-validation si le profil est `PENDING`.
  3. `UserReportedAbuseEvent` (`community.user.reported`) → suspension automatique du profil mentor signalé.

## 3. Principaux Endpoints (`/api/mentorship/**`)
- `GET /api/mentorship/mentors`
- `GET /api/mentorship/mentors/{userId}/status` *(appelé par `community-service`)*
- `POST /api/mentorship/mentors/apply` *(appelle `community-service`)*
- `PATCH /api/mentorship/mentors/{userId}/verify` *(publie `MentorVerifiedEvent`)*
- `POST /api/mentorship/mentors/{userId}/slots` & `GET /api/mentorship/slots`
- `POST /api/mentorship/slots/{slotId}/book` *(transaction ACID anti-double-booking)*
- `PATCH /api/mentorship/sessions/{sessionId}/complete` *(publie `MentorshipSessionCompletedEvent`)*
- `GET /api/mentorship/events`
