# Guide de Validation — Semaine 13 (Pré-Intégration) — Étudiant 6 (Anas)

## 1. Architecture de tes 2 Microservices (Persistance Polyglotte)

Suite au passage de `notification-service` en service commun à toute l'équipe, ton périmètre complet comprend **2 microservices Spring Boot 3.4 / Java 17** parfaitement complémentaires, plus **Eureka Server** et **API Gateway** pour la démonstration en conditions réelles :

| Service | Port | Base de données | Rôle Métier | Justification BD |
| :--- | :---: | :--- | :--- | :--- |
| **`eureka-server`** | `8761` | *Aucune* | Registre de découverte des services | Résolution dynamique `lb://...` |
| **`api-gateway`** | `8080` | *Aucune* | Point d'entrée unique, CORS, validation JWT HS512 & injection `X-User-Id` | Reverse-proxy Spring Cloud Gateway |
| **`community-service`** | `8086` | **MongoDB 6.0** (`skillquest_community`) | Forum Q&A, commentaires imbriqués, groupes d'étude, ressources, modération | Documents hiérarchiques & flexibles |
| **`mentorship-service`** | `8089` | **PostgreSQL 15** (`skillquest_mentorship`, serveur commun `5432`) | Profils mentors, créneaux de coaching, réservations ACID, sessions notées | Intégrité ACID + verrou pessimiste anti-double-booking |

---

## 2. Matrice des Communications Réelles (Synchrone REST & Asynchrone RabbitMQ)

### A. Communications Synchrones REST (Bidirectionnelles)
1. **`mentorship-service` → `community-service`** :
   - `GET /api/community/users/{userId}/stats` lors de `POST /api/mentorship/mentors/apply`.
   - Vérifie les contributions réelles (solutions acceptées, votes, ressources) et refuse si des abus sont ouverts. Auto-valide le mentor si éligible.
2. **`community-service` → `mentorship-service`** :
   - `GET /api/mentorship/mentors/{userId}/status` lors de la consultation des fils du forum (`GET /api/community/threads`).
   - Affiche en direct le badge **Mentor Vérifié** (`authorMentorVerified`) et sa note moyenne (`authorMentorRating`).
3. **Prêt pour l'intégration finale (Semaine 14)** :
   - `community-service` et `mentorship-service` appellent aussi `auth-service` (`:8081`, `GET /api/auth/users/{id}/summary`) et `gamification-service` (`:8084`, `GET /api/certifications/{userId}`) avec repli (*fallback*) propre si un service collègue est arrêté.

### B. Communications Asynchrones RabbitMQ (Exchange Topic `skillquest.events` + DLQ + Idempotence)
| Événement | Routing Key | Émetteur | Consommateur | Effet Métier Automatique |
| :--- | :--- | :--- | :--- | :--- |
| `HelpfulCommentVotedEvent` | `community.comment.upvoted` | `community-service` | `mentorship-service` | +5 pts de réputation communautaire |
| `SolutionAcceptedEvent` | `community.solution.accepted` | `community-service` | `mentorship-service` | +20 pts + auto-validation si `PENDING` |
| `UserReportedAbuseEvent` | `community.user.reported` | `community-service` | `mentorship-service` *(+ `auth-service`)* | Suspension immédiate du mentor (`SUSPENDED`) |
| `MentorVerifiedEvent` | `mentorship.mentor.verified` | `mentorship-service` | `community-service` | Promotion automatique dans `certifiedMentorIds` des groupes d'étude |
| `MentorshipSessionCompletedEvent` | `mentorship.session.completed` | `mentorship-service` | `community-service` | Création automatique d'une fiche de révision (`SharedResource`) dans MongoDB |
| `BadgeUnlockedEvent` | `gamification.badge.unlocked` | `gamification-service` | `community-service` | Promotion automatique dans les groupes d'étude (intégration Semaine 14) |

---

## 3. Démarrage Rapide pour la Soutenance

### Option 1 — Démarrage local rapide (Recommandé pour démo rapide)
Double-cliquer ou lancer depuis `Backend/` :
```bat
start-validation-semaine13.bat
```
Puis exécuter le script de vérification automatisée via la Gateway :
```powershell
cd Backend
powershell -ExecutionPolicy Bypass -File .\test-validation-semaine13.ps1
```

### Option 2 — 100% Docker Compose
```powershell
cd Backend
docker compose -f docker-compose.etudiant6.yml --profile full up -d --build
```

---

## 4. Scénario de Démonstration Devant l'Enseignant (5 minutes)

1. **Eureka (`http://localhost:8761`)** : montrer `API-GATEWAY`, `COMMUNITY-SERVICE` et `MENTORSHIP-SERVICE` en statut `UP`.
2. **Swagger UI** : montrer `/swagger-ui.html` sur `8086` et `8088`.
3. **REST Synchrone #1 (`community` → `mentorship`)** : appeler `GET http://localhost:8080/api/community/threads` → montrer `authorMentorVerified: true` et `enrichedFromMentorshipService: true`.
4. **REST Synchrone #2 (`mentorship` → `community`)** : appeler `POST http://localhost:8080/api/mentorship/mentors/apply` pour Sarah (`9823f4a1-7c2a-4a61-b952-000000000001`) → montrer `syncedFromCommunityService: true`, `communityReputationScore` calculé depuis MongoDB et auto-validation `VERIFIED`.
5. **Transaction ACID Anti-Double-Booking** : réserver un créneau `POST /api/mentorship/slots/{id}/book` (`201 Created`), puis rejouer la même requête (`409 Conflict`).
6. **RabbitMQ Asynchrone (`mentorship` → `community`)** : clôturer la session (`PATCH /api/mentorship/sessions/{id}/complete`), montrer le message dans RabbitMQ (`http://localhost:15672`), puis appeler `GET http://localhost:8080/api/community/groups/grp_demo_1/resources` → la fiche `[Compte-rendu Mentorat]` apparaît automatiquement dans MongoDB !
7. **RabbitMQ Asynchrone (`community` → `mentorship`)** : voter `+1` sur `cmt_demo_1` (`POST /api/community/comments/cmt_demo_1/vote`) → vérifier que `communityReputationScore` d'Anas a augmenté de +5 dans PostgreSQL !
8. **Backoffice Admin & CRUD Complet (`ROLE_ADMIN`)** :
   - Ouvrir `http://localhost:8086/admin.html` (ou `http://localhost:8088/admin.html`), se connecter avec le compte Admin (`admin.demo@esprit.tn` / `AdminDemo2026!`) pour obtenir le jeton JWT `ROLE_ADMIN`.
   - Routes protégées `ROLE_ADMIN` (`401` sans jeton, `403` si `ROLE_STUDENT`) :
     - **`/api/community/admin/**`** : `overview`, CRUD complet `threads`, `comments`, `groups`, `resources`, modération `reports` (`PATCH /status`, `DELETE`).
     - **`/api/mentorship/admin/**`** : `overview`, CRUD complet `mentors` (`POST`/`PUT`/`verify`/`suspend`/`DELETE`), `slots` (`POST`/`PUT`/`DELETE`), `sessions` (`GET`/`PUT`/`DELETE`).
