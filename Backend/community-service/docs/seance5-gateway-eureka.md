# Séance 5 — API Gateway, Eureka et Test de Démo pour community-service

## 1. Découverte de services (Eureka)
Le service s'enregistre auprès d'Eureka sous le nom **`COMMUNITY-SERVICE`** (`spring.application.name`).

| Variable | Défaut | Rôle |
| :--- | :--- | :--- |
| `EUREKA_URL` | `http://localhost:8761/eureka` | Adresse du serveur Eureka |
| `EUREKA_ENABLED` | `true` | Mettre `false` (ou `--spring.profiles.active=dev`) pour démarrer sans Eureka |

## 2. Route à ajouter dans l'API Gateway (`Spring Cloud Gateway`)
```yaml
        - id: community-service
          uri: lb://community-service
          predicates:
            - Path=/api/community/**
```

## 3. Scénario de validation en ligne (Synchrone REST + Asynchrone RabbitMQ)

### A. Lancer l'infrastructure locale
```powershell
cd Backend\community-service
docker compose up -d
# Optionnel si auth-service (Sabri) n'est pas lancé :
node demo\fake-auth-and-gamif.js
# Démarrer community-service :
.\mvnw.cmd spring-boot:run
```
Interface Swagger UI : `http://localhost:8086/swagger-ui.html`
Console RabbitMQ : `http://localhost:15672` (`guest` / `guest`)

### B. Tester la communication SYNCHRONE REST (`community-service` -> `auth-service:8081`)
1. Créer un fil :
```bash
curl -X POST http://localhost:8086/api/community/threads \
  -H "Content-Type: application/json" \
  -d '{"targetType":"COURSE","targetId":"crs_spring_01","authorId":"9823f4a1-7c2a-4a61-b952-000000000001","title":"Question sur RabbitMQ","contentMarkdown":"Comment fonctionne TopicExchange ?","tags":["RabbitMQ","Spring"]}'
```
2. Consulter le fil (`GET /api/community/threads/{id}`) :
   - La réponse contient `"authorName": "Sarah Benali"` et `"enrichedFromAuthService": true`, récupérés en direct auprès de `auth-service` (`GET /api/auth/users/{id}/summary`).

### C. Tester la communication ASYNCHRONE RabbitMQ (Publication + Consommation)
1. **Publication (`UserReportedAbuseEvent`) :**
```bash
curl -X POST http://localhost:8086/api/community/reports \
  -H "Content-Type: application/json" \
  -d '{"targetType":"THREAD","targetContentId":"thr_1","targetUserId":"bad-user-01","reporterId":"9823f4a1-7c2a-4a61-b952-000000000001","reason":"Spam publicitaire"}'
```
   - La réponse renvoie `"eventPublishedToRabbitMq": true` et le message est publié sur l'exchange `skillquest.events` (routing key `community.user.reported`).
2. **Consommation (`BadgeUnlockedEvent` depuis `gamification-service`) :**
   - Créer un groupe d'étude puis y rejoindre avec `userId = 9823f4a1-7c2a-4a61-b952-000000000001`.
   - Dans RabbitMQ (`http://localhost:15672` > *Exchanges* > `skillquest.events` > *Publish message*), publier avec routing key `gamification.badge.unlocked` :
```json
{
  "eventId": "6f1c2a90-1234-4abc-9def-000000000001",
  "userId": "9823f4a1-7c2a-4a61-b952-000000000001",
  "badgeId": 1,
  "badgeCode": "FIRST_STEPS",
  "badgeTitle": "Premiers pas",
  "totalXP": 50,
  "unlockedAt": "2026-11-30T21:05:00Z"
}
```
   - Dans les logs de `community-service`, `BadgeUnlockedListener` consomme le message et promeut l'utilisateur dans `certifiedMentorIds` du groupe.
