# Job Notification Service (Node.js) – e-mails du Job Board

> **Intégration :** ce service vient de la branche `job`, où il s'appelait `notification-service`. La branche
> `integration` contient déjà un `notification-service` en Spring Boot (port 8087 : quiz, badges, WebSocket).
> Les deux traitent des événements différents et sont donc conservés : celui-ci garde les e-mails de recrutement
> (offre, candidature, invitation) sur le port **8088**, avec sa propre base `skillquest_job_notifications`.

## 📌 1. Présentation du Service
Ce microservice assure la diffusion d'alertes instantanées dans le navigateur via le protocole **WebSocket** ainsi que l'envoi d'e-mails transactionnels asynchrones.

- **Port local :** `8088`
- **Responsable :** Support Transverse (Couvert avec l'Étudiant 6 / Équipe)
- **Bases de données :** **Redis 7** (sessions WebSockets actives en mémoire) + **MongoDB 6.0** (`skillquest_job_notifications`)
- **Justification du choix :** Redis permet d'identifier en une fraction de milliseconde si l'utilisateur est connecté et de router le message vers la bonne instance de socket. MongoDB assure la persistance pérenne de l'historique des notifications avec horodatage et état lu / non lu.

### 🚧 État d'avancement

- **Technologie :** Node.js 24 (non Spring Boot, comme demandé pour ce service commun) : Express (API), `amqplib` (RabbitMQ), `nodemailer` (e-mails), pilote `mongodb`.
- **Déjà développé et testé :**
  - consommation de `JobMatchFoundEvent` (émis par `job-board-service` pour chaque étudiant qui remplit les règles de recrutement d'une nouvelle offre) et **envoi de l'e-mail** correspondant ;
  - historique des notifications dans MongoDB (`skillquest_job_notifications`), **sans doublon** même si RabbitMQ livre deux fois le même événement (index unique sur `eventId`) ;
  - e-mail au **recruteur** quand un étudiant postule (`JobApplicationSubmittedEvent`) et quand l'administrateur accepte ou refuse son offre (`JobOfferReviewedEvent`, clé `job.offer.reviewed`) ;
  - publication de `NotificationDispatchedEvent` après chaque e-mail envoyé ;
  - `GET /api/notifications` et `PUT /api/notifications/{id}/read`, protégés par le JWT de `auth-service`.
- **Pas encore développé :** WebSocket et Redis (alertes en direct), consommation de `CodeSolutionPassedEvent`, `BadgeUnlockedEvent`, route `POST /api/notifications/direct-email`.
- **Lancer :** `npm install` puis `npm start` (MongoDB, RabbitMQ et un serveur SMTP requis). **Tester :** `npm test` (84 tests, sans MongoDB ni RabbitMQ).
- **E-mails en local :** sans configuration, les e-mails vont vers un serveur SMTP de développement local (ils sont enregistrés dans un fichier, aucun e-mail réel ne part).
- **Envoyer de vrais e-mails :** copier `.env.example` en `.env` (ignoré par git, vos identifiants ne sont jamais publiés), renseigner `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS` et `MAIL_FROM`, puis vérifier avec `npm run test-mail -- adresse@exemple.com` **avant** de publier une offre. Le port 465 ouvre une connexion SSL/TLS, les autres ports exigent STARTTLS : l'identifiant et le mot de passe ne circulent jamais en clair. Avec Gmail : validation en 2 étapes, puis « mot de passe d'application » (`SMTP_HOST=smtp.gmail.com`, `SMTP_PORT=587`). Mailtrap (`smtp.mailtrap.io`) sert aux tests de préproduction : il capture les e-mails dans une boîte de test et ne les livre pas.

### Événement consommé : `JobMatchFoundEvent`
- **Routing key :** `job.match.found`, queue `notification.job_match.queue`, exchange `skillquest.events`.
- **Qui le publie :** `job-board-service`, un événement par étudiant éligible, quand un recruteur publie une offre. Il contient tout ce qu'il faut pour écrire l'e-mail (offre, entreprise, lieu, contrat, compétences, XP minimum, nom et e-mail de l'étudiant, score de compatibilité).
- **Effet :** e-mail « Nouvelle offre pour vous : {titre} chez {entreprise} » avec un bouton vers la page des offres, plus une notification `NEW_JOB_MATCH` dans l'historique de l'étudiant.
- **Un événement inexploitable** (champ manquant, e-mail invalide) est écarté et journalisé sans bloquer la file. **Si l'e-mail ne part pas** (SMTP en panne), l'échec est enregistré (`email.status = FAILED`).

### Événement consommé : `JobApplicationStatusChangedEvent`
- **Routing key :** `job.application.status_changed`, queue `notification.application_status.queue`, exchange `skillquest.events`.
- **Qui le publie :** `job-board-service`, quand le recruteur change le statut d'une candidature (il y joint l'e-mail et le nom du candidat) ou quand l'étudiant la retire.
- **Effet :** e-mail à l'étudiant selon la décision, plus une notification `APPLICATION_STATUS` dans son historique :
  - `INTERVIEW` : « Vous êtes retenu pour un entretien » ; quand le recruteur a fixé une date, l'e-mail la donne (heure de Tunis), indique le lieu ou le lien de visio et propose un bouton **Ajouter à Google Calendar** (lien « TEMPLATE » pré-rempli, sans clé API). Si l'entretien est déplacé, un nouvel e-mail « Entretien déplacé » part ;
  - `ACCEPTED` : « Félicitations, votre candidature est acceptée » ;
  - `REJECTED` : « Votre candidature n'a pas été retenue ».
- **Ignorés (rien n'est envoyé ni enregistré) :** retrait par l'étudiant, retour à « en cours d'examen », adresse du candidat absente. Un même événement n'envoie jamais deux e-mails.

### Événement consommé : `JobTalentInvitedEvent`
- **Routing key :** `job.talent.invited`, queue `notification.talent_invited.queue`, exchange `skillquest.events`.
- **Qui le publie :** `job-board-service`, quand un recruteur invite un étudiant de son vivier de talents à postuler (une seule fois par offre et par étudiant). L'événement contient l'offre et l'adresse de l'étudiant : le recruteur ne la voit jamais.
- **Effet :** e-mail « {entreprise} vous invite à postuler : {titre} » (l'e-mail précise que l'invitation n'engage à rien), plus une notification `TALENT_INVITATION` dans l'historique de l'étudiant. Même traitement que les autres événements : jamais deux e-mails pour un même événement, adresses de test ignorées avec un vrai SMTP.

---

## 📐 2. Conception & Diagramme de Classes

```mermaid
classDiagram
    class UserNotification {
        +UUID id
        +String recipientUserId
        +NotificationType type
        +String title
        +String message
        +Boolean isRead
        +DateTime createdAt
        +markAsRead()
    }

    class WebSocketSessionRegistry {
        +Map activeSessions
        +registerSession(userId, session)
        +removeSession(userId)
        +isUserOnline(userId) Boolean
    }

    class EmailNotificationJob {
        +UUID id
        +String toEmail
        +String subject
        +String templateName
        +EmailStatus status
        +DateTime scheduledAt
    }

    UserNotification ..> WebSocketSessionRegistry : routé en direct vers
    UserNotification ..> EmailNotificationJob : déclenche si hors-ligne
```

### Description des Entités
- **`UserNotification`** : Modèle de données persistant de l'alerte adressée à un apprenant ou recruteur.
- **`WebSocketSessionRegistry`** : Registre en mémoire Redis conservant la correspondance entre `userId` et les connexions actives de socket.
- **`EmailNotificationJob`** : Tâche d'envoi d'e-mail différé (SMTP / Mailtrap) pour les alertes prioritaires lorsque l'utilisateur est déconnecté.

---

## ⚡ 3. Exigences Techniques AWD – Interactions Inter-Services

> **En résumé :**
> - **Synchrone (REST) :** Reçoit des requêtes de `auth-service` pour expédier immédiatement des e-mails sensibles (activation, mot de passe).
> - **Asynchrone (Publie) :** Émet `NotificationDispatchedEvent` pour confirmer qu'une alerte a bien été délivrée.
> - **Asynchrone (Consomme) :** Écoute les événements des autres services (`CodeSolutionPassedEvent`, `BadgeUnlockedEvent`, `JobApplicationSubmittedEvent`) pour envoyer des alertes WebSockets en direct ou par e-mail.

### 3.1. Communication Synchrone REST (Au moins 1)
- **Appel reçu depuis :** `auth-service` (Port 8081)
- **Endpoint exposé :** `POST http://localhost:8088/api/notifications/direct-email`
- **Explication simple :** Quand un utilisateur s'inscrit ou demande à réinitialiser son mot de passe, `auth-service` contacte directement ce service en REST pour lancer l'envoi immédiat de l'e-mail.

### 3.2. Publication d'un Événement Métier (Au moins 1)
- **Événement publié :** `NotificationDispatchedEvent`
- **Exchange RabbitMQ :** `skillquest.events` (Topic `notification.alert.dispatched`)
- **Explication simple :** Le service publie cet événement chaque fois qu'un message est remis pour garder une trace et vérifier que le système d'alertes fonctionne.

### 3.3. Consommation d'un Événement Métier (Au moins 1)
- **Événements consommés :**
  1. `CodeSolutionPassedEvent` : Envoie une notification félicitant l'élève dès qu'un exercice est réussi.
  2. `BadgeUnlockedEvent` : Affiche une alerte animée sur l'écran quand un badge est débloqué.
  3. `JobApplicationSubmittedEvent` : Préviens immédiatement le recruteur qu'un élève a postulé à son offre.
- **Explication simple :** Si l'utilisateur est connecté sur le site, le message apparaît en temps réel à l'écran grâce aux WebSockets. S'il est déconnecté, le service lui envoie un e-mail.

---

## 📋 4. Principaux Contrats d'API

| Méthode | Route | Description | Code Succès | Erreurs Possibles |
| :--- | :--- | :--- | :---: | :--- |
| `WS` | `/ws/notifications` | Connexion permanente WebSocket (Upgrade) | `101 Switching Protocols` | `401 Unauthorized` |
| `GET` | `/api/notifications` | Historique des alertes de l'utilisateur connecté | `200 OK` | `401 Unauthorized` |
| `PUT` | `/api/notifications/{id}/read` | Marquer une alerte comme lue | `200 OK` | `404 Not Found` |
| `POST` | `/api/notifications/direct-email` | Envoi synchrone d'un e-mail transactionnel | `202 Accepted` | `400 Bad Request` |

---

## ⚙️ 5. Configuration d'Environnement (`.env`)

```properties
PORT=8088
REDIS_URL=redis://localhost:6379
MONGODB_URI=mongodb://root:rootpassword@localhost:27017/skillquest_job_notifications?authSource=admin
RABBITMQ_URI=amqp://guest:guest@localhost:5672
SMTP_HOST=smtp.mailtrap.io
SMTP_PORT=2525
```
