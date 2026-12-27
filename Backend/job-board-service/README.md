# Job Board & Tech Recruitment Service (Microservice 4 – Étudiant 5)

## 📌 1. Présentation du Service
Ce microservice relie les entreprises cherchant des profils techniques aux développeurs de SkillQuest. Il met en place un algorithme de matching basé sur les compétences réelles validées sur la plateforme.

- **Port local :** `8085`
- **Responsable :** Étudiant 5
- **Technologie :** Spring Boot 3.3 (Java 17), Spring Data MongoDB, Spring AMQP (RabbitMQ)
- **Base de données :** **MongoDB 6.0** (`skillquest_jobs`)
- **Justification de la base :** Les offres de recrutement comportent des structures variables (tags de compétences disparates, contrats variés, descriptions riches) qui se prêtent idéalement à un modèle de documents NoSQL avec indexation textuelle et géographique.

---

## 📐 2. Conception & Diagramme de Classes

```mermaid
classDiagram
    class JobPosting {
        +String id
        +String recruiterId
        +String companyName
        +String jobTitle
        +String description
        +String location
        +ContractType contractType
        +List~String~ requiredSkills
        +Integer minimumRequiredXP
        +Boolean open
        +DateTime postedAt
        +closeJob()
        +reopen()
        +update(...)
    }

    class JobApplication {
        +String id
        +String jobPostingId
        +String candidateId
        +ApplicationStatus status
        +Integer verifiedCandidateXP
        +List~String~ verifiedBadges
        +Integer matchingScore
        +DateTime appliedAt
        +updateStatus(newStatus)
    }

    class CandidateMatchingProfile {
        +String candidateId
        +Integer totalXP
        +List~String~ verifiedSkillTags
        +calculateMatch(jobPosting) Integer
    }

    JobPosting "1" --> "*" JobApplication : reçoit
    JobApplication ..> CandidateMatchingProfile : évalué avec
```

### Description des Entités
- **`JobPosting`** : Annonce d'emploi ou de stage publiée par une entreprise avec ses critères d'éligibilité (XP minimum, tags demandés).
- **`JobApplication`** : Dossier de postulation d'un apprenant avec horodatage, score de matching calculé et statut de suivi (UNDER_REVIEW, INTERVIEW, ACCEPTED, REJECTED, WITHDRAWN).
- **`CandidateMatchingProfile`** : Objet valeur représentant le snapshot des compétences validées lors de la postulation.

**Score de matching (0 à 100)** : `70 %` de couverture des compétences demandées par l'offre (une compétence est validée si un badge ou un certificat du candidat la contient comme mot entier : `java` ne correspond pas à `javascript`) + `30 %` pour l'XP du candidat rapportée à l'XP minimum exigée (plafonné à 100 % de ce terme).

---

## ⚡ 3. Exigences Techniques AWD – Interactions Inter-Services

> **En résumé :**
> - **Synchrone (REST) :** Appelle `gamification-service` pour vérifier les vrais badges d'un élève qui postule.
> - **Asynchrone (Publie) :** Émet `JobApplicationSubmittedEvent` pour avertir le recruteur qu'un candidat a postulé.
> - **Asynchrone (Consomme) :** Écoute `BadgeUnlockedEvent` pour recalculer les offres d'emploi compatibles avec l'élève.

### 3.1. Communication Synchrone REST (Au moins 1)
- **Appel émis vers :** `gamification-service` (Port 8084)
- **Endpoint appelé :** `GET http://localhost:8084/api/certifications/:candidateId`
- **Explication simple :** Quand un candidat postule à une offre, le service demande en direct à `gamification-service` son total de points et ses badges certifiés pour prouver son niveau au recruteur.
- **Si `gamification-service` est injoignable :** la candidature est refusée avec `503` (la vérification doit être réelle). Pour `GET /api/jobs/matched`, le service retombe sur le dernier profil connu du candidat (snapshot MongoDB `candidate_profiles`).

**Deuxième appel synchrone : `course-service` (Port 8082)** — `GET http://localhost:8082/api/courses?tag={compétence}`. Quand un étudiant clique sur « Que me manque-t-il ? » (`GET /api/jobs/{id}/skill-gap`), le service calcule les compétences demandées qu'il n'a pas encore validées puis demande à `course-service` les cours qui portent ce tag, pour lui proposer de quoi les acquérir. Si `course-service` ne répond pas, l'écart de compétences est quand même renvoyé (`coursesAvailable: false`) : cette fonctionnalité ne bloque jamais la consultation des offres. L'adresse se règle avec `COURSE_SERVICE_URL`.

**Troisième appel synchrone (sortant) : Nominatim / OpenStreetMap** — pour afficher le lieu d'une offre sur une carte (Leaflet, côté pages), un traitement planifié (`JobGeocodingScheduler`, toutes les 2 minutes, 25 offres au plus par passage) interroge `GET https://nominatim.openstreetmap.org/search?q={lieu}&countrycodes=tn&format=jsonv2&limit=1` pour les offres qui n'ont pas encore de `latitude` / `longitude`. C'est gratuit et sans clé API ; les règles d'usage de Nominatim sont respectées (User-Agent qui identifie l'application, une requête par seconde au plus, résultats gardés en mémoire). Seul le texte du lieu est envoyé. Les recherches sont limitées à la Tunisie par défaut (`GEOCODING_COUNTRIES=tn,fr` pour ajouter un pays ; vide = monde entier), sinon un nom comme « lac » est placé n'importe où. Si le service ne répond pas ou ne connaît pas le lieu, l'offre reste simplement sans carte. `GEOCODING_ENABLED=false` coupe ces appels.

### 3.2. Publication d'un Événement Métier (Au moins 1)
- **Événement publié :** `JobApplicationSubmittedEvent`
- **Exchange RabbitMQ :** `skillquest.events` (Topic `job.application.submitted`)
- **Explication simple :** Dès qu'un candidat dépose son dossier, le service publie cet événement pour que le recruteur reçoive immédiatement un e-mail et une notification avec le score de compatibilité.

**Deuxième événement publié :** `JobApplicationStatusChangedEvent` (routing key `job.application.status_changed`, même exchange). Il part quand le recruteur change le statut d'une candidature (entretien, acceptation, refus) ou que le candidat la retire : `notification-service` peut ainsi prévenir la bonne personne. Le payload contient `previousStatus` et `newStatus`.

**Troisième événement publié : `JobMatchFoundEvent`** (routing key `job.match.found`, même exchange), consommé par `notification-service` qui envoie l'e-mail. Quand un recruteur publie une offre, le service cherche **en arrière-plan** les étudiants qui remplissent les règles de recrutement et publie **un événement par étudiant** :
1. leur **XP atteint le minimum** exigé par l'offre ;
2. ils ont **validé au moins une des compétences demandées** (ou l'offre n'en exige aucune) ;
3. leur compte est **actif**, a le rôle **étudiant** et une **adresse e-mail** (lue auprès de `auth-service`).

Ce sont les critères des offres recommandées (`GET /api/jobs/matched`). Un étudiant n'est **jamais notifié deux fois** pour la même offre (index unique en base), la publication de l'offre n'attend pas l'envoi (réponse en moins de 200 ms), et une panne de gamification-service, d'auth-service ou de RabbitMQ n'empêche jamais la publication. **Limite connue :** les étudiants sont pris dans le classement de gamification-service, qui est limité à **50 étudiants** ; au-delà, un endpoint de recherche par XP côté gamification serait nécessaire. Désactivable avec `NOTIFICATIONS_ENABLED=false` ; 200 étudiants au plus par offre.

### 3.3. Consommation d'un Événement Métier (Au moins 1)
- **Événement consommé :** `BadgeUnlockedEvent` (émis par `gamification-service`)
- **Queue écoutée :** `job_board.badge_unlocked.queue`
- **Binding :** routing key `gamification.badge.unlocked` sur l'exchange `skillquest.events`
- **Explication simple :** Dès qu'un élève débloque un nouveau badge, le service recalcule automatiquement les offres d'emploi qui correspondent à son nouveau profil (le profil du candidat est rafraîchi, puis `GET /api/jobs/matched` en tient compte).

---

## 📋 4. Principaux Contrats d'API

Authentification : JWT émis par `auth-service` dans l'en-tête `Authorization: Bearer <token>` (le champ `sub` identifie l'utilisateur, le champ `roles` donne ses rôles).

| Méthode | Route | Qui | Description | Code Succès | Erreurs Possibles |
| :--- | :--- | :--- | :--- | :---: | :--- |
| `POST` | `/api/jobs` | `ROLE_RECRUITER`, `ROLE_ADMIN` | Dépôt d'une offre, avec une date limite de candidature facultative (`applicationDeadline`) : l'offre se ferme toute seule le lendemain | `201 Created` | `400 Bad Request`, `401 Unauthorized`, `403 Forbidden` |
| `GET` | `/api/jobs` | Public | Recherche paginée des offres ouvertes (`q`, `skill`, `location`, `contractType` dont `PFE`, `workMode` = `ON_SITE` / `HYBRID` / `REMOTE`, `page`, `size`) | `200 OK` | `400 Bad Request` |
| `GET` | `/api/jobs/{id}` | Public | Détail d'une offre | `200 OK` | `404 Not Found` |
| `GET` | `/api/jobs/matched` | Utilisateur connecté | Offres recommandées selon les badges et l'XP de l'élève, triées par score | `200 OK` | `401 Unauthorized`, `503 Service Unavailable` |
| `GET` | `/api/jobs/{id}/skill-gap` | `ROLE_STUDENT` | Compétences manquantes pour l'offre, avec les cours proposés par `course-service` (appel synchrone) | `200 OK` | `401`, `403`, `404`, `503` (gamification injoignable) |
| `POST` | `/api/jobs/{id}/apply` | `ROLE_STUDENT` | Postuler avec vérification synchrone du profil | `201 Created` | `401`, `403`, `404 Not Found`, `409 Conflict` (déjà postulé, offre fermée ou date limite dépassée), `422` (XP insuffisante), `503` (gamification injoignable) |
| `PATCH` | `/api/jobs/{id}/close` | Recruteur propriétaire, `ROLE_ADMIN` | Fermer une offre | `200 OK` | `403`, `404` |
| `GET` | `/api/jobs/{id}/applications` | Recruteur propriétaire, `ROLE_ADMIN` | Candidatures reçues, les mieux notées d'abord | `200 OK` | `403`, `404` |
| `GET` | `/api/jobs/{id}/talents` | Recruteur propriétaire, `ROLE_ADMIN` | **Vivier de talents** : meilleurs étudiants pour l'offre, classés par compatibilité (appels à `gamification-service` et `auth-service`, e-mail jamais exposé) | `200 OK` | `403`, `404`, `409`, `503` |
| `POST` | `/api/jobs/{id}/talents/{candidateId}/invite` | Recruteur propriétaire, `ROLE_ADMIN` | Inviter un étudiant à postuler (e-mail via RabbitMQ puis `notification-service`), une seule fois par offre | `200 OK` | `403`, `404`, `409`, `503` |
| `PATCH` | `/api/jobs/{id}/applications/{applicationId}/status` | Recruteur propriétaire, `ROLE_ADMIN` | Changer le statut (`UNDER_REVIEW`, `INTERVIEW`, `ACCEPTED`, `REJECTED`) ; avec `INTERVIEW`, `interviewAt` (futur) et `interviewLocation` fixent l'entretien (e-mail avec lien Google Calendar) | `200 OK` | `400`, `403`, `404` |
| `GET` | `/api/jobs/mine` | `ROLE_RECRUITER`, `ROLE_ADMIN` | Mes offres, ouvertes et fermées | `200 OK` | `401`, `403` |
| `PUT` | `/api/jobs/{id}` | Recruteur propriétaire, `ROLE_ADMIN` | Modifier une offre (les candidatures sont conservées ; modifiée par un recruteur, elle repasse en validation) | `200 OK` | `400`, `403`, `404` |
| `PATCH` | `/api/jobs/{id}/reopen` | Recruteur propriétaire, `ROLE_ADMIN` | Rouvrir une offre fermée | `200 OK` | `403`, `404` |
| `GET` | `/api/jobs/stats` | `ROLE_RECRUITER`, `ROLE_ADMIN` | Statistiques : offres ouvertes/fermées, candidatures par statut, répartition des scores de compatibilité, résultats par offre, compétences les plus demandées | `200 OK` | `401`, `403` |
| `GET` | `/api/jobs/stats/overview` | Tout utilisateur connecté | Statistiques de **toute la plateforme** : offres les plus recrutées, entreprises qui recrutent le plus, compétences les plus demandées, taux de recrutement (sans donnée personnelle) | `200 OK` | `401` |
| `GET` | `/api/jobs/applications/mine` | `ROLE_STUDENT` | Mes candidatures avec l'état de chacune | `200 OK` | `401`, `403` |
| `DELETE` | `/api/jobs/applications/{applicationId}` | `ROLE_STUDENT` (propriétaire) | Retirer ma candidature (le recruteur est notifié) | `200 OK` | `403`, `404`, `409` (déjà acceptée ou refusée) |

Statuts d'une candidature : `UNDER_REVIEW`, `INTERVIEW`, `ACCEPTED`, `REJECTED`, et `WITHDRAWN` (retirée par le candidat, que le recruteur ne peut plus modifier).

Format des erreurs : `{ "timestamp", "status", "error", "message" }`. Une base de données injoignable renvoie `503`, une erreur imprévue `500` sans détail technique.

Documentation interactive (Swagger UI) : `http://localhost:8085/swagger-ui.html`

**Page web du module** : `http://localhost:8085/` affiche la barre de tous les modules du projet (avec leur statut en ligne / hors ligne) ; un clic sur **Job Board** ouvre l'interface du module : recherche d'offres, offres recommandées, publication d'offres, candidatures et changement de statut. La connexion utilise un compte de l'auth-service (`http://localhost:8081`).

---

## ⚙️ 5. Configuration d'Environnement (`.env`)

```properties
PORT=8085
MONGODB_URI=mongodb://root:rootpassword@localhost:27017/skillquest_jobs?authSource=admin
GAMIFICATION_SERVICE_URL=http://localhost:8084
RABBITMQ_URI=amqp://guest:guest@localhost:5672
JWT_SECRET=<même secret que app.jwt.secret de auth-service>
AUTH_SERVICE_URL=http://localhost:8081
NOTIFICATIONS_ENABLED=true
```

Un exemple complet est dans `.env.example`.

---

## 🚀 6. Lancer et tester le service

```bash
# 1. Démarrer MongoDB et RabbitMQ (Docker requis)
docker compose up -d

# 2. Lancer le service
./mvnw spring-boot:run        # Windows : mvnw.cmd spring-boot:run

# 3. Lancer les tests
./mvnw test
```

**Tests (95)** : calcul du score de matching, services (candidature, retrait, statuts, offres, recommandations, statistiques), API et droits d'accès (401 / 403 / 400 / 409 / 422 / 503), et **17 tests d'intégration contre une vraie MongoDB** (recherche texte, filtres, pagination, unicité des candidatures, agrégations des statistiques de la plateforme). Ces derniers utilisent la base dédiée `skillquest_jobs_it`, vidée avant et après, et sont **ignorés automatiquement** si MongoDB ne répond pas sur `localhost:27017`. Les autres tests n'ont besoin ni de MongoDB ni de RabbitMQ.

Sans Docker, installer MongoDB 6 et RabbitMQ en local. Une MongoDB locale sans authentification demande de surcharger l'URI (l'URI par défaut utilise `root` / `rootpassword`) :

```powershell
$env:MONGODB_URI = "mongodb://localhost:27017/skillquest_jobs"
.\mvnw.cmd spring-boot:run
``` Le service a besoin de MongoDB au démarrage ; si RabbitMQ est arrêté, le service démarre quand même et journalise l'échec de publication.
