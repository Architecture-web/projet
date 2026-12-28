# Community, Study Groups & Resource Sharing Service (Microservice 5 – Étudiant 6)

## 📌 1. Présentation du Service
Ce microservice anime la dimension sociale et collaborative de **SkillQuest**. Suite à la réorganisation post-Séance 4 (passage de `notification-service` en service commun non Spring Boot et remplacement de l'ancien service `Sandbox` par `Événements et webinaires`), ce service regroupe :
1. **Un forum d'entraide Q&A** (discussions liées aux cours, webinaires ou thèmes généraux, réponses imbriquées, votes `+1/-1` et validation de la meilleure réponse).
2. **Des groupes d'étude & partage de ressources** *(remplace l'ancien bloc Notifications / Peer-Review Sandbox)* : création de cercles d'entraide et partage de fiches de révision, résumés et liens utiles entre apprenants.
3. **Un système de modération & signalement d'abus** connecté au service d'authentification.

- **Technologie :** Spring Boot 3 / Java 17 (Spring Web, Spring Data MongoDB, Spring AMQP, Eureka Client)
- **Port local :** `8086`
- **Responsable :** Anas (Étudiant 6)
- **Base de données :** **MongoDB 6.0** (`skillquest_community`) — base dédiée au service (*Database-per-Service*)
- **Justification de la base :** Les fils de discussion hiérarchiques, commentaires imbriqués (réponses à des réponses), groupes d'étude avec listes de membres et ressources partagées s'organisent naturellement sous forme de documents JSON flexibles et arborescents sans jointures SQL coûteuses.

---

## 📐 2. Conception & Diagramme de Classes

```mermaid
classDiagram
    class ForumThread {
        +String id
        +TargetType targetType
        +String targetId
        +String authorId
        +String authorName
        +String authorAvatarUrl
        +String title
        +String contentMarkdown
        +List~String~ tags
        +Integer upvotesCount
        +Integer repliesCount
        +Boolean isResolved
        +String acceptedCommentId
        +DateTime createdAt
        +upvote()
        +markResolved(commentId)
    }

    class ThreadComment {
        +String id
        +String threadId
        +String parentCommentId
        +String authorId
        +String authorName
        +String contentMarkdown
        +Integer score
        +Boolean isAccepted
        +DateTime createdAt
        +addScore(delta)
    }

    class StudyGroup {
        +String id
        +String name
        +String description
        +String topicTag
        +String courseId
        +String eventId
        +String creatorId
        +List~String~ memberIds
        +List~String~ certifiedMentorIds
        +Boolean isPrivate
        +DateTime createdAt
        +joinMember(userId)
        +promoteMentor(userId)
    }

    class SharedResource {
        +String id
        +String groupId
        +String authorId
        +String authorName
        +String title
        +ResourceType resourceType
        +String contentOrUrl
        +List~String~ tags
        +Integer likesCount
        +DateTime createdAt
        +like()
    }

    class AbuseReport {
        +String id
        +ReportTargetType targetType
        +String targetContentId
        +UUID targetUserId
        +String reporterId
        +String reason
        +ReportStatus status
        +DateTime reportedAt
    }

    ForumThread "1" *-- "*" ThreadComment : regroupe
    ThreadComment "1" *-- "*" ThreadComment : réponses imbriquées
    StudyGroup "1" *-- "*" SharedResource : contient
    ForumThread ..> AbuseReport : peut faire l'objet de
    SharedResource ..> AbuseReport : peut faire l'objet de
```

### Description des Entités
- **`ForumThread`** : Fil principal de discussion rattaché à un cours, un webinaire ou un thème général (`COURSE`, `EVENT`, `GENERAL`).
- **`ThreadComment`** : Réponse technique rédigée par un apprenant, pouvant répondre à un autre commentaire (`parentCommentId`) et être marquée comme solution acceptée (`isAccepted`).
- **`StudyGroup`** : Groupe d'entraide communautaire autour d'un sujet, d'un cours ou d'un webinaire, regroupant membres et mentors certifiés.
- **`SharedResource`** : Fiche de révision, résumé ou lien utile (`NOTE`, `LINK`, `SUMMARY`) partagé au sein d'un groupe d'étude.
- **`AbuseReport`** : Signalement d'un comportement inapproprié ou d'un contenu abusif.
- **`ProcessedEvent`** *(technique)* : journal d'idempotence en base MongoDB pour éviter de retraiter deux fois un même événement RabbitMQ (`eventId`).

---

## ⚡ 3. Exigences Techniques AWD – Interactions Inter-Services

> **En résumé :**
> - **Synchrone (REST) :** Appelle `mentorship-service` (`8088`) pour afficher le badge *Mentor Vérifié* et la note moyenne, expose `GET /api/community/users/{userId}/stats` à `mentorship-service`, et appelle `auth-service` (`8081`) / `gamification-service` (`8084`).
> - **Asynchrone (Publie) :** Émet `HelpfulCommentVotedEvent`, `SolutionAcceptedEvent`, `GroupResourceSharedEvent` et `UserReportedAbuseEvent` sur `skillquest.events`.
> - **Asynchrone (Consomme) :** Écoute `MentorVerifiedEvent` et `MentorshipSessionCompletedEvent` (depuis `mentorship-service`), ainsi que `BadgeUnlockedEvent` (depuis `gamification-service`).

### 3.1. Communication Synchrone REST (Au moins 1)
- **Appel émis vers :** `auth-service` (Port `8081` – Sabri)
- **Endpoint appelé :** `GET http://localhost:8081/api/auth/users/{authorId}/summary`
- **Réponse attendue (`UserSummaryResponse`) :** `{ id, fullName, email, roles, isActive, avatarUrl }`
- **Explication simple :** Quand un étudiant consulte un fil du forum, une ressource ou un groupe d'étude, `community-service` ne stocke que l'`authorId` (règle *Database-per-Service*). Il appelle en direct `auth-service` pour afficher le vrai nom et l'avatar de l'auteur sans dupliquer les comptes utilisateurs.
- **Appel synchrone complémentaire (optionnel) :** `GET http://localhost:8084/api/certifications/{userId}` auprès de `gamification-service` (Aziz Toumi) pour afficher les badges certifiés d'un membre dans un groupe d'étude.

### 3.2. Publication d'Événements Métiers (Au moins 1)
- **Exchange RabbitMQ :** `skillquest.events` (Type : `topic`)
- **Événements publiés :**
  1. `UserReportedAbuseEvent` (Routing Key : `community.user.reported`) :
     - **Explication simple :** Lorsqu'un utilisateur signale un contenu abusif (`POST /api/community/reports`), cet événement est envoyé vers `auth-service` (`auth.abuse_reported.queue`) afin de suspendre automatiquement le compte si le seuil de signalements est dépassé.
     - **Payload JSON (aligné sur `auth-service`) :**
       ```json
       {
         "eventId": "evt_abuse_9f12a3b4",
         "eventType": "USER_REPORTED_ABUSE",
         "targetUserId": "9823f4a1-7c2a-4a61-b952-000000000001",
         "reason": "Spam et langage inapproprié sur le forum",
         "reporterId": "1029ab42-1111-2222-3333-000000000002",
         "timestamp": "2026-11-30T21:00:00Z"
       }
       ```
  2. `HelpfulCommentVotedEvent` (Routing Key : `community.comment.upvoted`) & `GroupResourceSharedEvent` (Routing Key : `community.resource.shared`) :
     - **Explication simple :** Prévient le service commun `notifications-service` lorsqu'une réponse reçoit un vote positif ou qu'une nouvelle ressource est partagée dans un groupe d'étude.

### 3.3. Consommation d'un Événement Métier (Au moins 1)
- **Événement consommé :** `BadgeUnlockedEvent` (émis par `gamification-service` sur `skillquest.events` avec la routing key `gamification.badge.unlocked`)
- **Queue écoutée :** `community.badge-unlocked.queue`
- **Explication simple :** Dès qu'un étudiant débloque un nouveau badge dans `gamification-service`, `community-service` consomme cet événement de manière asynchrone pour le promouvoir automatiquement dans la liste des mentors certifiés (`certifiedMentorIds`) des groupes d'étude qu'il a rejoints.
- **Payload JSON consommé (aligné sur `gamification-service`) :**
  ```json
  {
    "eventId": "6f1c2a90-1234-4abc-9def-000000000001",
    "userId": "2fa48b10-5678-4abc-9def-000000000002",
    "badgeId": 1,
    "badgeCode": "FIRST_STEPS",
    "badgeTitle": "Premiers pas",
    "totalXP": 50,
    "unlockedAt": "2026-11-30T21:05:00Z"
  }
  ```
- **Extension prévue avec les autres services :** Possibilité d'écouter également `course.completed` (`Course Content` – Yassine) ou un événement de création de webinaire (`Événements et webinaires` – Rayen) pour créer automatiquement un groupe d'étude dédié.

---

## 📋 4. Principaux Contrats d'API

Toutes les routes publiques passent par l'**API Gateway** (`http://localhost:8080/api/community/**`) avec un token JWT valide (`Authorization: Bearer <token>`).

### Forum Q&A & Votes
| Méthode | Route | Description | Code Succès | Erreurs Possibles |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/api/community/threads?targetId={id}&tag={tag}` | Liste des discussions filtrées par cours/webinaire/tag | `200 OK` | `400 Bad Request` |
| `POST` | `/api/community/threads` | Création d'une nouvelle question | `201 Created` | `400 Bad Request`, `401 Unauthorized` |
| `GET` | `/api/community/threads/{id}` | Détail d'un fil + commentaires imbriqués + auteur enrichi via `auth-service` | `200 OK` | `404 Not Found` |
| `POST` | `/api/community/threads/{id}/comments` | Ajout d'un commentaire (ou réponse à `parentCommentId`) | `201 Created` | `401 Unauthorized`, `404 Not Found` |
| `POST` | `/api/community/comments/{id}/vote` | Voter (`+1` / `-1`) pour une réponse utile | `200 OK` | `400 Bad Request`, `404 Not Found` |
| `PATCH` | `/api/community/threads/{id}/resolve/{commentId}` | Marquer un commentaire comme meilleure réponse | `200 OK` | `403 Forbidden`, `404 Not Found` |

### Groupes d'Étude & Ressources Partagées
| Méthode | Route | Description | Code Succès | Erreurs Possibles |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/api/community/groups` | Liste des groupes d'étude disponibles | `200 OK` | — |
| `POST` | `/api/community/groups` | Créer un nouveau groupe d'étude | `201 Created` | `400 Bad Request`, `401 Unauthorized` |
| `POST` | `/api/community/groups/{id}/join` | Rejoindre un groupe d'étude | `200 OK` | `404 Not Found`, `409 Conflict` |
| `GET` | `/api/community/groups/{id}/resources` | Consulter les ressources partagées du groupe | `200 OK` | `404 Not Found` |
| `POST` | `/api/community/groups/{id}/resources` | Partager une fiche, un résumé ou un lien dans le groupe | `201 Created` | `401 Unauthorized`, `403 Forbidden` |
| `POST` | `/api/community/resources/{id}/like` | Aimer une ressource partagée | `200 OK` | `404 Not Found` |

### Modération & Signalements
| Méthode | Route | Description | Code Succès | Erreurs Possibles |
| :--- | :--- | :--- | :---: | :--- |
| `POST` | `/api/community/reports` | Signaler un contenu ou utilisateur abusif (émet `UserReportedAbuseEvent`) | `201 Created` | `400 Bad Request`, `401 Unauthorized` |

---

## ⚙️ 5. Configuration d'Environnement (`.env` / `application.yml`)

```properties
PORT=8086
MONGODB_URI=mongodb://root:rootpassword@localhost:27017/skillquest_community?authSource=admin
AUTH_SERVICE_URL=http://localhost:8081
GAMIFICATION_SERVICE_URL=http://localhost:8084
RABBITMQ_URI=amqp://guest:guest@localhost:5672
EUREKA_URL=http://localhost:8761/eureka
EUREKA_ENABLED=true
JWT_SECRET=skillquest_super_secret_jwt_key_2026_at_least_256_bits_long_and_robust_security
```
