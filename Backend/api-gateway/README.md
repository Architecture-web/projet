# API Gateway (Point d'Entrée Unique)

Seule adresse que le navigateur doit connaître : **http://localhost:8080**. La gateway reçoit toutes les requêtes, les
contrôle, puis les envoie au bon microservice. Elle demande à **Eureka** l'adresse de chaque service.

- **Port :** `8080`
- **Responsable :** toute l'équipe (infrastructure commune)
- **Technologie :** Spring Cloud Gateway (Java 17). Aucune base de données ; Redis compte les requêtes.

## Ce qu'elle fait

1. **Routage** vers les services (table ci-dessous), WebSocket compris, et vers les pages web.
2. **Contrôle du jeton JWT** : jeton absent, faux ou expiré → `401`, sans déranger le service.
3. **Limite de requêtes** par utilisateur connecté, sinon par adresse IP : 20 par seconde, avec des pointes de 100.
   Au-delà : `429`. Si Redis est arrêté, la limite est suspendue et le site continue de fonctionner.
4. **CORS** : un seul endroit pour les sites autorisés.
5. **Filtrage** : `X-Internal-Key` et l'adresse IP annoncée par un client ne sont jamais transmises.
6. **Service arrêté** → `503` au lieu d'une erreur inattendue.

Les services gardent leurs propres contrôles (rôle, propriétaire, jeton révoqué).

## Routes

| Adresse publique | Service | Jeton demandé par la gateway |
| :--- | :--- | :--- |
| `/`, `/*.html`, `/*.js`, `/*.css` | `auth-service` (pages web) | Non |
| `/api/auth/**` | `auth-service` | Non : le service protège lui-même ses routes privées |
| `/api/gamification/**`, `/api/certifications/**` | `gamification-service` | Non en lecture (`GET`), oui sinon |
| `/api/quizzes/**`, `/api/admin/**` | `gamification-service` | Oui |
| `/api/jobs/**` | `job-board-service` | Non pour `GET /api/jobs` et `GET /api/jobs/{id}`, oui sinon |
| `/api/notifications/**` | `notification-service` | Oui |
| `/api/job-notifications/**` | `job-notification-service` (reçoit `/api/notifications/**`) | Oui |
| `/ws/notifications` | `notification-service` (WebSocket) | Le service vérifie le jeton placé dans l'URL |
| `/api/services` | la gateway elle-même : services inscrits dans Eureka | Non |

**Fermées, même avec un jeton** (appels entre services seulement) : `/api/notifications/direct-email` et
`POST /api/gamification/profiles`.

### Ajouter un service

1. Le service s'inscrit dans Eureka avec son `spring.application.name`.
2. Ajouter une route dans [application.yml](src/main/resources/application.yml) :

```yaml
        - id: course
          uri: lb://course-service
          predicates:
            - Path=/api/courses/**
          filters:
            - *limit
```

3. Ses lectures publiques, s'il y en a, s'ajoutent dans
   [SecurityConfig](src/main/java/com/skillquest/gateway/SecurityConfig.java). Tout le reste demande un jeton.

## Différence avec le plan initial

Les en-têtes `X-User-Id`, `X-User-Email` et `X-User-Role` ne sont pas ajoutés. Chaque service vérifie déjà le jeton
lui-même ; croire un simple en-tête permettrait à quiconque atteint directement un service de se faire passer pour un autre.

## Configuration

| Variable | Défaut | Rôle |
| :--- | :--- | :--- |
| `PORT` | `8080` | Port d'écoute |
| `JWT_SECRET` | valeur de développement | Le même secret que `auth-service` |
| `EUREKA_URL` | `http://localhost:8761/eureka` | Serveur Eureka |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` | Compteurs de la limite de requêtes |
| `RATE_LIMIT_PER_SECOND`, `RATE_LIMIT_BURST` | `20`, `100` | Débit continu et pointe autorisée |
| `CORS_ALLOWED_ORIGINS` | ports 8081, 3000 et 5500 | Sites autorisés en plus de la gateway |

**En production**, n'ouvrir que le port 8080 : les ports directs (8081 à 8088) servent au développement. `auth-service` lit
l'adresse du client transmise par la gateway (`FORWARD_HEADERS_STRATEGY=native`) ; elle serait falsifiable sur son port direct.

## Lancer et tester

`./start-all.sh` ou `./start-all.sh --docker` à la racine démarre la gateway en dernier. Tests : `mvn test` (ni Eureka ni
Redis nécessaires).

```bash
curl http://localhost:8080/api/services     # services en marche
curl http://localhost:8080/api/jobs         # public : 200
curl -i http://localhost:8080/api/quizzes   # sans jeton : 401
```
