# Serveur Eureka (découverte de services)

Annuaire des microservices SkillQuest : chaque service s'y inscrit sous son nom, avec son adresse et son port.

- Tableau de bord : http://localhost:8761
- Spring Boot 3.3.5, Spring Cloud 2023.0.3, Java 17

## Démarrer

Dans IntelliJ : lancer la configuration **EurekaApplication**. En ligne de commande :

```bash
mvn spring-boot:run
```

Démarrer Eureka **avant** les autres services (sinon ils réessaient en arrière-plan).

## Services inscrits

| Nom dans Eureka        | Port | Inscription |
| :--------------------- | :--- | :---------- |
| `JOB-BOARD-SERVICE`    | 8085 (2e instance : 8091) | client Eureka Spring |
| `GAMIFICATION-SERVICE` | 8084 | client Eureka Spring (branche `gamification`) |
| `NOTIFICATION-SERVICE` | 8087 | API REST d'Eureka (service Node.js) |

`auth-service` n'est pas encore client Eureka.

Côté client, deux variables : `EUREKA_URL` (défaut `http://localhost:8761/eureka`) et `EUREKA_ENABLED`
(`false` pour démarrer sans Eureka).

## Lancer deux instances du même service (comme en cours)

1. Menu des configurations (en haut) → **Edit Configurations…**
2. Sélectionner `JobBoardServiceApplication` → **Copy Configuration** (Ctrl+D)
3. **Modify options** → **Add VM options** → `-Dserver.port=8091`
4. Lancer les deux : Eureka affiche `JOB-BOARD-SERVICE` avec deux instances.

La configuration `JobBoardServiceApplication-instance` est déjà prête dans le dossier `.run/`.
