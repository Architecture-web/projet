# Contrats d'API & Spécifications des Événements – SkillQuest
## Documentation Technique pour les 6 Microservices (Séance 4 & Implémentation)

Ce document formalise l'ensemble des contrats d'interfaces (endpoints REST, corps de requêtes/réponses, codes HTTP et événements RabbitMQ) pour permettre à chaque membre de l'équipe de développer son service en totale indépendance.

---

## 📑 Sommaire

1. [Normes Globales & Headers](#normes-globales--headers)
2. [Service Commun : Auth & Identity Service](#1-service-commun--auth--identity-service-port-8081)
3. [Microservice 1 : Course Content Service](#2-microservice-1--course-content-service-port-8082)
4. [Microservice 2 : Code Execution & Sandbox Service](#3-microservice-2--code-execution--sandbox-service-port-8083)
5. [Microservice 3 : Gamification & Certification Service](#4-microservice-3--gamification--certification-service-port-8084)
6. [Microservice 4 : Job Board & Recruitment Service](#5-microservice-4--job-board--recruitment-service-port-8085)
7. [Microservice 5 : Community & Peer-Review Service](#6-microservice-5--community--peer-review-service-port-8086)
8. [Microservice 6 : Notification & Alert Service](#7-microservice-6--notification--alert-service-port-8087)
9. [Spécification des Événements Asynchrones (RabbitMQ)](#8-spécification-des-événements-asynchrones-rabbitmq)

---

## Normes Globales & Headers

Toutes les requêtes passent par l'**API Gateway** (`http://localhost:8080`).

### Contrôles faits par la Gateway
- Jeton absent, faux ou expiré sur une route privée : `401`. Trop de requêtes : `429`. Service arrêté : `503`.
- L'en-tête `Authorization` est transmis tel quel : chaque service vérifie le jeton et y lit l'utilisateur et ses rôles.
  Aucun en-tête `X-User-*` n'est ajouté.
- `POST /api/gamification/profiles` et `/api/notifications/direct-email` sont réservées aux appels entre services : `403`.
- Les notifications du Job Board sont sous `/api/job-notifications/**` (adresse interne : `/api/notifications/**`, port 8088).
- `GET /api/services` (public) : noms des services en marche.

Table complète des routes : [Backend/api-gateway/README.md](../Backend/api-gateway/README.md).

### Format Standard des Réponses d'Erreur
```json
{
  "timestamp": "2026-11-08T10:15:30Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Le champ 'email' est obligatoire et doit être valide.",
  "path": "/api/auth/register"
}
```

---

## 1. Service Commun : Auth & Identity Service (Port 8081)

### `POST /api/auth/register`
- **Description :** Inscription d'un nouvel utilisateur (Apprenant, Instructeur, Recruteur).
- **Request Body :**
  ```json
  {
    "email": "sarah.dev@example.com",
    "password": "SecurePassword123!",
    "firstName": "Sarah",
    "lastName": "Benali",
    "role": "ROLE_STUDENT"
  }
  ```
- **Responses :**
  - `201 Created` :
    ```json
    {
      "userId": "usr_9823f4a1",
      "email": "sarah.dev@example.com",
      "message": "Compte créé avec succès"
    }
    ```
  - `409 Conflict` : Email déjà utilisé.
  - `400 Bad Request` : Mot de passe trop faible ou champs manquants.

### `POST /api/auth/login`
- **Description :** Authentification et délivrance des tokens.
- **Request Body :**
  ```json
  {
    "email": "sarah.dev@example.com",
    "password": "SecurePassword123!"
  }
  ```
- **Responses :**
  - `200 OK` :
    ```json
    {
      "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6...",
      "refreshToken": "d8e27c10-8b1b-4...",
      "tokenType": "Bearer",
      "expiresIn": 900,
      "user": {
        "id": "usr_9823f4a1",
        "email": "sarah.dev@example.com",
        "role": "ROLE_STUDENT"
      }
    }
    ```
  - `401 Unauthorized` : Identifiants invalides.
  - `403 Forbidden` : mot de passe correct, mais e-mail non vérifié ou compte suspendu.
  - `429 Too Many Requests` : 5 échecs pour ce compte ; réessayer après 15 minutes.

### `POST /api/auth/reset-password`
- **Request Body :** `{ "email": "sarah.dev@example.com", "token": "123456", "newPassword": "..." }`. Le code reçu par e-mail
  n'est valable que pour ce compte, une seule fois, pendant 15 minutes.
- **Responses :** `200 OK` ; `400 Bad Request` (code faux, expiré ou déjà utilisé) ; `429` après 5 codes faux.

### `GET /api/auth/users/{id}/summary`
- **Description :** Nom, rôles, état et avatar d'un utilisateur.
- **Authentification obligatoire :** `Authorization: Bearer <jeton>` pour un utilisateur, ou `X-Internal-Key: <clé>` pour un
  microservice (variable `INTERNAL_API_KEY`, la même pour tous les services).
- **E-mail :** renvoyé seulement à l'utilisateur lui-même, à un recruteur, à un administrateur ou à un microservice ; sinon `null`.
- **Responses :** `200 OK` ; `401 Unauthorized` ; `404 Not Found`.

### `GET /api/auth/admin/users` (réservé à `ROLE_ADMIN`)
- **Description :** tous les comptes, quel que soit leur mode d'inscription, du plus récent au plus ancien, avec les totaux.
- **Query Params (facultatifs) :** `search` (nom ou e-mail), `provider` (`LOCAL`, `GOOGLE`, `GITHUB`),
  `status` (`ACTIVE`, `PENDING`, `BLOCKED`), `page=0`, `size=20` (100 au plus).

### `POST /api/auth/admin/users/{id}/block` et `/unblock` (réservé à `ROLE_ADMIN`)
- **Request Body de `block` (facultatif) :** `{ "reason": "Spam" }`, montré à l'utilisateur quand il essaie de se connecter.
- **Effet :** toutes les sessions sont fermées aussitôt dans tous les services (`auth.token.revoked`) et toute connexion est
  refusée (mot de passe, Google, GitHub). `unblock` rend l'accès et remet les signalements à zéro.
- **Responses :** `200 OK` ; `401` ; `403` ; `404` ; `409 Conflict` (un administrateur ne peut pas être bloqué).

---

## 2. Microservice 1 : Course Content Service (Port 8082)

### `GET /api/courses`
- **Description :** Récupération de la liste paginée des formations.
- **Query Params :** `page=0`, `size=10`, `level=INTERMEDIATE`, `tag=JAVA`
- **Response `200 OK` :**
  ```json
  {
    "content": [
      {
        "id": "crs_java_adv_01",
        "title": "Java & Architecture Distribuée",
        "slug": "java-architecture-distribuee",
        "difficulty": "INTERMEDIATE",
        "modulesCount": 6,
        "totalDurationMinutes": 360,
        "tags": ["Java", "Spring Boot", "Microservices"]
      }
    ],
    "totalPages": 3,
    "totalElements": 28
  }
  ```

### `PUT /api/courses/{courseId}/progress`
- **Description :** Sauvegarde de l'avancement d'un élève.
- **Request Body :**
  ```json
  {
    "completedLessonId": "lsn_spring_boot_03"
  }
  ```
- **Response `200 OK` :**
  ```json
  {
    "courseId": "crs_java_adv_01",
    "completionPercentage": 45,
    "isCompleted": false
  }
  ```

---

## 3. Microservice 2 : Code Execution & Sandbox Service (Port 8083)

### `POST /api/submissions/run`
- **Description :** Exécution rapide contre les tests publics de l'énoncé.
- **Request Body :**
  ```json
  {
    "exerciseId": "ex_binary_search_01",
    "language": "JAVA",
    "sourceCode": "public class Solution { public int search(int[] nums, int target) { ... } }"
  }
  ```
- **Response `200 OK` :**
  ```json
  {
    "status": "SUCCESS",
    "allTestsPassed": true,
    "passedTests": 3,
    "totalTests": 3,
    "executionTimeMs": 42,
    "memoryUsedMb": 28.5
  }
  ```

### `POST /api/submissions/submit`
- **Description :** Évaluation globale définitive (tests publics + secrets).
- **Request Body :** Même format que `/run`.
- **Response `202 Accepted` :**
  ```json
  {
    "submissionId": "sub_847192",
    "status": "PENDING",
    "message": "Soumission mise en file d'attente d'évaluation"
  }
  ```

---

## 4. Microservice 3 : Gamification & Certification Service (Port 8084)

### `GET /api/gamification/leaderboard`
- **Description :** Classement des meilleurs développeurs par points d'XP.
- **Response `200 OK` :**
  ```json
  [
    { "rank": 1, "userId": "usr_9823f4a1", "fullName": "Sarah Benali", "totalXP": 3250, "badgesCount": 8 },
    { "rank": 2, "userId": "usr_1029ab42", "fullName": "Alexandre Martin", "totalXP": 2980, "badgesCount": 6 }
  ]
  ```

### `GET /api/certifications/:userId` *(Appel Inter-Service Synchrone utilisé par le Job Board)*
- **Description :** Renvoie les compétences certifiées d'un candidat.
- **Response `200 OK` :**
  ```json
  {
    "userId": "usr_9823f4a1",
    "totalXP": 3250,
    "level": "Senior Learner",
    "verifiedBadges": [
      { "id": "bdg_algo_master", "name": "Algorithmique Avancée", "obtainedAt": "2026-10-12" },
      { "id": "bdg_spring_pro", "name": "Expert Spring Boot", "obtainedAt": "2026-11-02" }
    ],
    "certifications": [
      {
        "certificateId": "cert_a91b2c",
        "title": "Architecte Microservices Certifié",
        "hash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
      }
    ]
  }
  ```

---

## 5. Microservice 4 : Job Board & Recruitment Service (Port 8085)

### `POST /api/jobs`
- **Description :** Dépôt d'une offre d'emploi par un recruteur.
- **Request Body :**
  ```json
  {
    "title": "Développeur Backend Java / Spring Boot",
    "companyName": "TechScale Solutions",
    "location": "Paris (Hybride)",
    "requiredSkills": ["Java", "Spring Boot", "RabbitMQ"],
    "minimumXP": 1500,
    "description": "Nous recrutons un développeur backend pour participer à la refonte microservices..."
  }
  ```
- **Response `201 Created` :**
  ```json
  {
    "jobId": "job_94812",
    "status": "PUBLISHED",
    "createdAt": "2026-11-08T11:00:00Z"
  }
  ```

- **Champs optionnels / règles :** `contractType` (`CDI` par défaut, ou `CDD`, `INTERNSHIP` = stage, `PFE` = projet de fin d'études, `APPRENTICESHIP` = alternance, `FREELANCE`), `workMode` (`ON_SITE` par défaut, `HYBRID` ou `REMOTE` = télétravail), `minimumXP` ≥ 0, 1 à 20 compétences de 50 caractères maximum. Les offres publiées avant `workMode` sont considérées sur place. Les réponses contenant une offre ajoutent `workMode`. Elles ajoutent aussi `latitude` et `longitude` (position du lieu pour la carte, absentes tant que le lieu n'a pas été trouvé : le Job Board les calcule en arrière-plan à partir de `location`, voir §Géocodage ci-dessous).
- **Géocodage (communication synchrone sortante) :** un traitement planifié du job-board-service interroge Nominatim (OpenStreetMap, sans clé API) `GET /search?q={lieu}&countrycodes=tn&format=jsonv2&limit=1` pour les offres sans position, au plus 1 requête par seconde. Seul le texte du lieu est envoyé. Une panne ou un lieu introuvable ne bloque jamais l'offre : elle reste simplement sans carte. Modifier `location` efface la position, qui est recalculée. Le recruteur peut aussi envoyer `latitude` et `longitude` (facultatifs, position choisie sur la carte) : elles priment alors sur le géocodage.

- **Droits :** `ROLE_RECRUITER` ou `ROLE_ADMIN`. Erreurs : `400` (validation), `401`, `403`.
- **Date limite (facultatif) :** `"applicationDeadline": "2026-12-31"` (AAAA-MM-JJ, aujourd'hui ou plus tard, sinon `400`). C'est le dernier jour où l'on peut postuler (inclus).

### Date limite et fermeture automatique
- Les réponses contenant une offre ajoutent `applicationDeadline` et `daysLeft` (jours restants : `0` = dernier jour, négatif = dépassée ; `null` sans date limite).
- Le lendemain de la date limite, l'offre **se ferme toute seule** : un passage planifié (au démarrage puis toutes les 15 minutes, `jobboard.expiration.interval`) ferme les offres ouvertes dont la date est passée. Entre deux passages, une offre expirée n'est déjà plus proposée (`GET /api/jobs`, `GET /api/jobs/matched`) et `POST /api/jobs/{id}/apply` répond `409`.
- Une offre expirée ne peut être ni acceptée (`approve`) ni rouverte (`reopen`) tant que sa date limite n'est pas modifiée (`PUT /api/jobs/{id}`) : `409`.
- L'e-mail « Nouvelle offre pour vous » (`JobMatchFoundEvent`) indique la date limite quand elle existe (champ `applicationDeadline`).

### Validation des offres par l'administrateur
- Une offre déposée par un recruteur est `PENDING` (réponse `PENDING_APPROVAL`) : invisible pour les étudiants. Celle d'un administrateur est publiée immédiatement.
- `GET /api/jobs/review?status=PENDING|APPROVED|REJECTED` *(`ROLE_ADMIN`)* : toutes les offres à gérer.
- `PATCH /api/jobs/{jobId}/approve` *(`ROLE_ADMIN`)* : publie l'offre ; les étudiants éligibles sont prévenus à ce moment-là.
- `PATCH /api/jobs/{jobId}/reject` *(`ROLE_ADMIN`)* : corps facultatif `{"reason": "..."}`, motif visible par le recruteur.
- Les réponses contenant une offre ajoutent `moderationStatus` et `rejectionReason`.

### `GET /api/jobs` *(public)*
- **Description :** Recherche paginée des offres **ouvertes**, les plus récentes d'abord.
- **Paramètres :** `q` (texte libre : titre, entreprise, description), `skill` (compétence exacte), `location` (ville, partielle), `contractType`, `page` (≥ 0, défaut 0), `size` (1 à 100, défaut 20).
- **Response `200 OK` :** `{ "content": [ { "id", "recruiterId", "companyName", "jobTitle", "description", "location", "contractType", "requiredSkills", "minimumRequiredXP", "open", "postedAt" } ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }`
- **Erreurs :** `400` (paramètre invalide, filtre de plus de 100 caractères).

### `GET /api/jobs/{jobId}` *(public)*
- **Response `200 OK` :** une offre (même format que ci-dessus). Erreur : `404`.

### `GET /api/jobs/matched` *(utilisateur connecté)*
- **Description :** Offres recommandées pour l'élève connecté : XP suffisante et au moins une compétence demandée validée par ses badges ou certificats (ou aucune exigence). Triées par score décroissant.
- **Response `200 OK` :** `[ { "job": { … }, "matchingScore": 100, "matchedSkills": 2 } ]`
- **Erreurs :** `401`, `503` (gamification-service injoignable et aucun profil mémorisé).

### `GET /api/jobs/{jobId}/skill-gap` *(`ROLE_STUDENT`)*
- **Description :** « Que me manque-t-il pour cette offre ? » Compare les compétences demandées avec celles que l'étudiant a validées (profil certifié de `gamification-service`) puis, pour chaque compétence manquante, appelle **en synchrone** `course-service` (`GET http://localhost:8082/api/courses?tag={compétence}&size=3`) pour proposer les cours qui l'enseignent.
- **Response `200 OK` :**
  ```json
  {
    "jobId": "job_94812", "jobTitle": "Développeur Backend Java", "matchingScore": 40,
    "currentXP": 800, "requiredXP": 1500, "meetsMinimumXP": false,
    "matchedSkills": ["Java"],
    "missingSkills": [
      { "skill": "Docker",
        "courses": [ { "id": "crs_docker_01", "title": "Docker pour les développeurs", "difficulty": "INTERMEDIATE",
                       "modulesCount": 6, "totalDurationMinutes": 360, "tags": ["Docker"] } ] }
    ],
    "coursesAvailable": true
  }
  ```
- **Si `course-service` est injoignable :** la réponse reste `200`, avec `coursesAvailable: false` et des listes de cours vides (l'écart de compétences est quand même fourni ; un seul appel est tenté, pas un par compétence). Au plus 5 compétences manquantes sont interrogées, 3 cours par compétence.
- **Erreurs :** `401`, `403`, `404` (offre inconnue ou non acceptée), `503` (gamification-service injoignable et aucun profil mémorisé).

### `POST /api/jobs/{jobId}/apply` *(`ROLE_STUDENT`)*
- **Description :** L'apprenant postule. Le service vérifie **en direct** son XP et ses badges auprès de `gamification-service` (`GET /api/certifications/:userId`).
- **Response `201 Created` :**
  ```json
  {
    "applicationId": "app_55419",
    "jobId": "job_94812",
    "applicantId": "usr_9823f4a1",
    "status": "UNDER_REVIEW",
    "matchingScore": 92
  }
  ```
- **Erreurs :** `404` (offre inconnue), `409` (déjà postulé, offre fermée ou date limite dépassée), `422` (XP inférieure au minimum exigé), `503` (gamification-service injoignable : la vérification est obligatoire).
- **Score de matching (0 à 100) :** 70 % de couverture des compétences demandées (mot entier, insensible à la casse) + 30 % d'XP rapportée à l'XP minimum.

### `GET /api/jobs/mine` *(`ROLE_RECRUITER`, `ROLE_ADMIN`)*
- **Description :** Toutes les offres du recruteur connecté, ouvertes et fermées.

### `PUT /api/jobs/{jobId}` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
Modifiée par un recruteur, l'offre repasse en attente (`PENDING`) et n'est plus visible jusqu'à la décision de l'administrateur.

- **Description :** Modifie une offre (même corps que `POST /api/jobs`). L'état ouvert/fermé et les candidatures reçues sont conservés.
- **Erreurs :** `400`, `403` (offre d'un autre recruteur), `404`.

### `PATCH /api/jobs/{jobId}/close` et `PATCH /api/jobs/{jobId}/reopen` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
- **Description :** Ferme une offre (elle disparaît de la recherche et n'accepte plus de candidatures) ou la rouvre. Réponse `200 OK` : l'offre. Erreurs : `403`, `404`.

### `GET /api/jobs/{jobId}/applications` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
- **Description :** Candidatures reçues, les mieux notées d'abord.
- **Response `200 OK` :** `[ { "id", "jobPostingId", "candidateId", "status", "verifiedCandidateXP", "verifiedBadges", "matchingScore", "appliedAt", "interviewAt", "interviewLocation" } ]` (`interviewAt` et `interviewLocation` valent `null` tant qu'aucun entretien n'est planifié)

### `PATCH /api/jobs/{jobId}/applications/{applicationId}/status` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
- **Request Body :** `{ "status": "INTERVIEW", "interviewAt": "2027-01-15T09:30:00Z", "interviewLocation": "https://meet.google.com/abc" }` avec `UNDER_REVIEW`, `INTERVIEW`, `ACCEPTED` ou `REJECTED`. `interviewAt` (date et heure ISO-8601, **dans le futur**) et `interviewLocation` (adresse ou lien de visio, 200 caractères max) sont facultatifs et réservés au statut `INTERVIEW` ; une valeur absente garde l'ancienne, ce qui permet de déplacer l'entretien sans retaper le lieu. Repasser en `UNDER_REVIEW` ou refuser efface l'entretien.
- **Effet :** publie `JobApplicationStatusChangedEvent` (voir §8) lorsque le statut change **ou que l'entretien est déplacé** ; l'étudiant reçoit alors un e-mail avec la date et un lien « Ajouter à Google Calendar ».
- **Erreurs :** `400` (statut inconnu, `WITHDRAWN` réservé au candidat, date passée, ou date/lieu d'entretien avec un autre statut que `INTERVIEW`), `403`, `404`, `409` (candidature déjà retirée par le candidat).

### `GET /api/jobs/stats` *(`ROLE_ADMIN`)*
- **Response `200 OK` :**
  ```json
  {
    "openJobs": 2, "closedJobs": 1, "totalApplications": 5,
    "applicationsByStatus": { "UNDER_REVIEW": 3, "INTERVIEW": 1, "ACCEPTED": 1, "REJECTED": 0, "WITHDRAWN": 0 },
    "averageMatchingScore": 72,
    "scoreDistribution": { "0-49": 1, "50-79": 1, "80-100": 3 },
    "perJob": [ { "jobId": "job_94812", "jobTitle": "Développeur Backend Java / Spring Boot", "open": true,
                  "applications": 4, "averageMatchingScore": 78, "shortlisted": 2 } ],
    "topSkills": [ { "skill": "Java", "jobs": 3 }, { "skill": "Spring Boot", "jobs": 2 } ]
  }
  ```
- **Détails :** `scoreDistribution` répartit les scores en trois tranches (candidatures retirées exclues) ; `shortlisted` compte les candidats en entretien ou acceptés ; `averageMatchingScore` vaut `null` s'il n'y a aucune candidature ; `topSkills` donne les 8 compétences les plus demandées dans les offres du recruteur.

### `GET /api/jobs/stats/overview` *(`ROLE_ADMIN`)*
- **Description :** Statistiques de **toute la plateforme** (tous recruteurs confondus), sans donnée personnelle sur les candidats. Un candidat est « recruté » quand sa candidature est au statut `ACCEPTED` ; les candidatures retirées sont ignorées.
- **Response `200 OK` :**
  ```json
  {
    "totalJobs": 19, "openJobs": 9, "totalApplications": 22, "totalRecruited": 10,
    "recruitmentRate": 45, "averageMatchingScore": 94,
    "topRecruitedJobs": [
      { "jobId": "job_1", "jobTitle": "Stage Cloud Native", "companyName": "CloudDistri", "open": true,
        "applications": 6, "shortlisted": 4, "recruited": 3, "averageMatchingScore": 100 }
    ],
    "topCompanies": [ { "companyName": "CloudDistri", "jobs": 3, "applications": 8, "recruited": 4 } ],
    "topSkills": [ { "skill": "Apprenti codeur", "jobs": 3 } ]
  }
  ```
- **Détails :** `topRecruitedJobs` (10 au maximum) est trié par nombre de recrutés puis de candidatures ; `topSkills` ne compte que les offres ouvertes, sans tenir compte de la casse ; `recruitmentRate` et `averageMatchingScore` valent `null` s'il n'y a aucune candidature. Calcul par agrégations MongoDB.
- **Erreurs :** `401`.

### `GET /api/jobs/{jobId}/talents` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
- **Description :** **Vivier de talents** : les meilleurs étudiants pour une offre acceptée, classés par compatibilité décroissante (puis XP). Appels synchrones : `gamification-service` (classement, XP, badges) puis `auth-service` (nom, compte actif). Seuls les étudiants dont l'XP atteint le minimum de l'offre et qui ont validé au moins une compétence demandée sont proposés (20 au maximum).
- **Response `200 OK` :** `{ "jobId", "jobTitle", "examined", "talents": [ { "candidateId", "fullName", "totalXP", "level", "matchingScore", "matchedSkills", "missingSkills", "verifiedBadges", "invited", "applicationStatus" } ] }`. `invited` : déjà invité à cette offre ; `applicationStatus` : statut de sa candidature s'il a déjà postulé (sinon `null`). **L'adresse e-mail n'est jamais exposée.**
- **Erreurs :** `403` (offre d'un autre recruteur), `404`, `409` (offre pas encore acceptée), `503` (`gamification-service` injoignable : sans classement le vivier ne peut pas être construit).

### `POST /api/jobs/{jobId}/talents/{candidateId}/invite` *(`ROLE_ADMIN`, ou `ROLE_RECRUITER` propriétaire de l'offre)*
- **Description :** invite un étudiant du vivier à postuler. Il reçoit un e-mail de la part de la plateforme (événement `JobTalentInvitedEvent`, voir §8) ; le recruteur ne voit jamais son adresse.
- **Response `200 OK` :** `{ "jobId", "candidateId", "candidateName", "invitedAt" }`
- **Erreurs :** `403`, `404` (étudiant introuvable, inactif ou qui n'est pas un compte étudiant), `409` (déjà invité à cette offre, a déjà postulé, XP minimum non atteinte, ou offre fermée / expirée), `503`.

### `GET /api/jobs/applications/mine` *(`ROLE_STUDENT`)*
- **Description :** Candidatures de l'élève connecté avec un résumé de l'offre.
- **Response `200 OK` :** `[ { "applicationId", "jobId", "jobTitle", "companyName", "location", "jobOpen", "status", "matchingScore", "appliedAt", "contractType", "workMode", "updatedAt" } ]` — `updatedAt` est la date du dernier changement de statut (la date de candidature tant que rien n'a changé). La page « Mes candidatures » en tire une frise Envoyée → Examen → Entretien → Décision et un filtre par statut.

### `DELETE /api/jobs/applications/{applicationId}` *(`ROLE_STUDENT`, propriétaire de la candidature)*
- **Description :** Retire sa candidature (statut `WITHDRAWN`, le recruteur est notifié). Retirer deux fois est sans effet.
- **Erreurs :** `404` (candidature inconnue ou d'un autre candidat), `409` (déjà acceptée ou refusée).

**Format des erreurs :** `{ "timestamp", "status", "error", "message" }`. Les erreurs imprévues renvoient `500` sans détail technique ; une base de données injoignable renvoie `503`.

---

## 6. Microservice 5 : Community & Peer-Review Service (Port 8086)

### `GET /api/community/threads?exerciseId={id}`
- **Description :** Récupération du fil de discussion associé à un exercice.
- **Response `200 OK` :**
  ```json
  [
    {
      "threadId": "thr_3321",
      "authorName": "Marc D.",
      "title": "Optimisation en O(log N) possible sur le test 4 ?",
      "upvotes": 12,
      "commentsCount": 4,
      "createdAt": "2026-11-07T18:22:00Z"
    }
  ]
  ```

### `POST /api/community/posts/{postId}/vote`
- **Description :** Voter pour une explication utile (+1 / -1).
- **Request Body :** `{ "value": 1 }`
- **Response `200 OK` :** `{ "newScore": 13 }`

---

## 7. Microservice 6 : Notification & Alert Service (Port 8087)

### `WS /ws/notifications`
- **Description :** Canal WebSocket persistant pour pousser les alertes en direct dans l'interface de l'étudiant.
- **Format du message reçu par le client :**
  ```json
  {
    "type": "BADGE_UNLOCKED",
    "title": "Nouveau badge débloqué !",
    "message": "Félicitations, vous avez obtenu le badge 'Clean Coder' (+50 XP).",
    "timestamp": "2026-11-08T12:00:00Z"
  }
  ```

---

## 8. Spécification des Événements Asynchrones (RabbitMQ)

- **Exchange Name :** `skillquest.events` (Type: `topic`)

### Événements de `auth-service`

| Événement | Routing key | Émetteur | Consommateurs | Payload |
| :--- | :--- | :--- | :--- | :--- |
| `UserRegisteredEvent` | `auth.user.registered` | `auth-service` | `notification-service` (message de bienvenue) | `eventId`, `eventType` = `USER_REGISTERED`, `userId`, `email`, `fullName`, `role`, `timestamp` |
| `TokenRevokedEvent` | `auth.token.revoked` | `auth-service` (déconnexion) | tous les services qui vérifient un JWT | `jti` (identifiant du jeton), `expiresAt` |
| `UserReportedAbuseEvent` | `community.user.reported` | `community-service` | `auth-service` (file `auth.abuse_reported.queue`) | `eventId`, `eventType` = `USER_REPORTED_ABUSE`, `targetUserId`, `reporterId`, `reason`, `timestamp` |

- `UserRegisteredEvent` peut être reçu deux fois avec le même `eventId` : le consommateur doit ignorer le doublon.
- Signalements : `targetUserId` et `reporterId` sont obligatoires. Une personne ne compte qu'une fois par compte signalé ;
  à 3 personnes différentes, le compte est suspendu. Un message inexploitable va dans `auth.dead-letter.queue`.

### Événement 1 : `CodeSolutionPassedEvent`
- **Routing Key :** `code.solution.passed`
- **Émetteur :** `code-execution-service`
- **Consommateurs :** `gamification-service`, `course-service`, `notification-service`
- **Payload JSON :**
  ```json
  {
    "eventId": "evt_9918274a",
    "eventType": "CODE_SOLUTION_PASSED",
    "userId": "usr_9823f4a1",
    "exerciseId": "ex_binary_search_01",
    "language": "JAVA",
    "executionTimeMs": 42,
    "memoryUsedMb": 28.5,
    "timestamp": "2026-11-08T12:00:00Z"
  }
  ```

### Événement 2 : `BadgeUnlockedEvent`
- **Routing Key :** `gamification.badge.unlocked`
- **Émetteur :** `gamification-service`
- **Consommateur :** `notification-service`
- **Payload JSON :**
  ```json
  {
    "eventId": "evt_441829",
    "eventType": "BADGE_UNLOCKED",
    "userId": "usr_9823f4a1",
    "badgeId": "bdg_algo_master",
    "badgeName": "Algorithmique Avancée",
    "xpAwarded": 50,
    "timestamp": "2026-11-08T12:00:01Z"
  }
  ```

### Événement 3 : `JobApplicationSubmittedEvent`
- **Routing Key :** `job.application.submitted`
- **Émetteur :** `job-board-service`
- **Consommateur :** `notification-service` (prévient le recruteur qu'un candidat a postulé)
- **Payload JSON :**
  ```json
  {
    "eventId": "7096a5d2-99cf-44ea-b538-7b73279437b3",
    "eventType": "JOB_APPLICATION_SUBMITTED",
    "applicationId": "6b1579afb9dee200adc55edd",
    "jobId": "6b15785eb9dee200adc55edc",
    "jobTitle": "Développeur Backend Java / Spring Boot",
    "companyName": "TechScale Solutions",
    "recruiterId": "99999999-9999-9999-9999-999999999999",
    "candidateId": "4663857e-a1cf-4a1e-9211-09b1b10c8371",
    "matchingScore": 92,
    "verifiedCandidateXP": 2000,
    "appliedAt": "2026-12-06T14:50:52Z",
    "recruiterEmail": "rh@techscale.tn",
    "recruiterName": "Rania RH",
    "candidateName": "Sarra Benali"
  }
  ```

### Événement 4 : `JobApplicationStatusChangedEvent`
- **Routing Key :** `job.application.status_changed`
- **Émetteur :** `job-board-service` (changement de statut par le recruteur, ou retrait par le candidat)
- **Consommateur :** `notification-service` (queue `notification.application_status.queue`) : envoie un **e-mail à l'étudiant** quand le recruteur le retient pour un entretien (`INTERVIEW`), accepte (`ACCEPTED`) ou refuse (`REJECTED`) sa candidature, et garde la notification `APPLICATION_STATUS` dans son historique. Les autres statuts (retrait par l'étudiant, retour à `UNDER_REVIEW`) ne donnent aucun message.
- **Adresse du candidat :** `candidateEmail` et `candidateName` sont lus auprès de `auth-service` quand c'est le recruteur qui change le statut. Ils valent `null` si `auth-service` ne répond pas (le changement de statut n'échoue pas, mais aucun e-mail ne part) ou lors d'un retrait par le candidat.
- **Payload JSON :**
  ```json
  {
    "eventId": "0d7c9a3e-1b1e-4c6e-9f55-2f3d6a8b7c10",
    "eventType": "JOB_APPLICATION_STATUS_CHANGED",
    "applicationId": "6b1579afb9dee200adc55edd",
    "jobId": "6b15785eb9dee200adc55edc",
    "jobTitle": "Développeur Backend Java / Spring Boot",
    "companyName": "TechScale Solutions",
    "recruiterId": "99999999-9999-9999-9999-999999999999",
    "candidateId": "4663857e-a1cf-4a1e-9211-09b1b10c8371",
    "previousStatus": "UNDER_REVIEW",
    "newStatus": "INTERVIEW",
    "changedAt": "2026-12-06T15:30:00Z",
    "candidateEmail": "sarra.benali@example.com",
    "candidateName": "Sarra Benali",
    "interviewAt": "2027-01-15T09:30:00Z",
    "interviewLocation": "https://meet.google.com/abc"
  }
  ```
- **Entretien :** `interviewAt` et `interviewLocation` valent `null` sans entretien planifié. Avec une date, l'e-mail la donne en heure de Tunis et contient un lien Google Calendar pré-rempli ; un entretien déplacé (statut `INTERVIEW` inchangé, nouvelle date) renvoie un e-mail « Entretien déplacé ».
- **Note :** `BadgeUnlockedEvent` (événement 2) est aussi consommé par `job-board-service` (queue `job_board.badge_unlocked.queue`) pour rafraîchir le profil de compétences du candidat.

### Événement 5 : `JobMatchFoundEvent`
- **Routing Key :** `job.match.found`
- **Émetteur :** `job-board-service` (un événement **par étudiant éligible**, quand une offre est publiée)
- **Consommateur :** `notification-service` (queue `notification.job_match.queue`) : envoie l'e-mail « Nouvelle offre pour vous » et enregistre la notification dans l'historique de l'étudiant
- **Règles d'éligibilité :** XP de l'étudiant ≥ XP minimum de l'offre, au moins une compétence demandée validée (ou aucune exigée), compte actif avec le rôle étudiant et une adresse e-mail
- **Payload JSON :**
  ```json
  {
    "eventId": "8b6f0c1e-3a7d-4b0a-9c55-2f6d1a9e7c10",
    "eventType": "JOB_MATCH_FOUND",
    "jobId": "6b158894438c4d6d5707d7bb",
    "jobTitle": "Stage Développeur Junior",
    "companyName": "CloudDistri",
    "location": "Tunis",
    "contractType": "INTERNSHIP",
    "requiredSkills": ["Apprenti codeur"],
    "minimumRequiredXP": 100,
    "candidateId": "4663857e-a1cf-4a1e-9211-09b1b10c8371",
    "candidateEmail": "sarra.demo@example.com",
    "candidateName": "Sarra Benali",
    "matchingScore": 100,
    "matchedSkills": 1,
    "publishedAt": "2026-12-06T16:08:52Z"
  }
  ```
- **Idempotence :** `eventId` est unique ; `notification-service` n'envoie qu'un seul e-mail même si l'événement est livré plusieurs fois.

### Événement 6 : `NotificationDispatchedEvent`
- **Routing Key :** `notification.alert.dispatched`
- **Émetteur :** `notification-service`, après chaque e-mail envoyé
- **Payload JSON :** `{ "eventId", "eventType": "NOTIFICATION_DISPATCHED", "notificationId", "recipientUserId", "channel": "EMAIL", "sourceEventId", "dispatchedAt" }`

### Événement 6 : `JobTalentInvitedEvent`
- **Routing Key :** `job.talent.invited`
- **Émetteur :** `job-board-service` (un événement quand un recruteur clique sur « Inviter à postuler » dans son vivier de talents ; un étudiant n'est invité qu'une fois par offre)
- **Consommateur :** `notification-service` (queue `notification.talent_invited.queue`) : envoie l'e-mail « {entreprise} vous invite à postuler » et enregistre une notification `TALENT_INVITATION` dans l'historique de l'étudiant
- **Payload JSON :** mêmes champs que `JobMatchFoundEvent` (offre, entreprise, lieu, contrat, compétences, XP minimum, étudiant, score, date limite) avec `"eventType": "JOB_TALENT_INVITED"` et `invitedAt` à la place de `publishedAt`.

### Événement 7 : `JobOfferReviewedEvent`
- **Routing Key :** `job.offer.reviewed`
- **Émetteur :** `job-board-service` (l'administrateur accepte ou refuse une offre)
- **Consommateur :** `job-notification-service` (queue `notification.offer_reviewed.queue`) : e-mail au recruteur et notification `OFFER_REVIEWED` dans son historique
- **Payload JSON :** `{ "eventId", "eventType": "JOB_OFFER_REVIEWED", "jobId", "jobTitle", "companyName", "recruiterId", "recruiterEmail", "recruiterName", "decision": "APPROVED" | "REJECTED", "reason", "reviewedAt" }`

