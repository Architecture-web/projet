# SkillQuest – Plateforme d'Apprentissage & Recrutement IT

> **Projet AWD – Architecture Web Distribuée**  
> **Classe :** 4SSA2| **Groupe :** WebNexus

---

## 🎯 Description du Projet

**SkillQuest** est une plateforme web distribuée orientée microservices qui combine l'apprentissage en ligne modulaire (*style Coursera*) avec un moteur d'évaluation de code en temps réel dans une sandbox sécurisée (*style LeetCode*), le tout connecté à un portail de recrutement technique basé sur des compétences certifiées.

Pour une description détaillée et les schémas techniques, consultez **[Documentation/Architecture.md](Documentation/Architecture.md)**.

---

## 👥 Répartition des Rôles (Équipe de 6 Personnes)

| Membre | Microservice | Responsabilité | Base de données |
| :--- | :--- | :--- | :--- |
| **Membre 1 (Équipe)** | **Auth & Identity Service** *(Commun)* | Authentification, JWT, rôles RBAC | **PostgreSQL** |
| **Membre 2** | **Course Content Service** | Modules de cours, leçons, progression | **MongoDB** |
| **Membre 3** | **Code Execution Service** | Sandbox d'exécution de code isolée & tests | **Redis + PostgreSQL** |
| **Membre 4** | **Gamification Service** | Système d'XP, badges et certificats PDF | **PostgreSQL** |
| **Membre 5** | **Job Board Service** | Offres tech, matching compétences/profils | **MongoDB** |
| **Membre 6** | **Community Service** | Forums d'entraide, votes et revue de code | **MongoDB** |
| *(Transverse)* | **Notification Service** | Alertes WebSockets temps réel et e-mails | **Redis + MongoDB** |

---

## 🚀 Lancer le projet en local

Prérequis : Docker, Java 17 ou plus, Maven, Node.js 20 ou plus.

```bash
./start-all.sh           # bases de données, RabbitMQ, boîte mail de test, puis tous les services
./start-all.sh --build   # idem, en recompilant d'abord les services Java
./stop-all.sh            # arrête tout (les données sont conservées)
```

### Tout lancer dans Docker

Seul Docker est nécessaire (ni Java, ni Maven, ni Node.js) :

```bash
./start-all.sh --docker                            # construit les images puis démarre tout
docker compose --profile app ps                    # état des conteneurs
docker compose --profile app logs -f auth-service  # journaux d'un service
./stop-all.sh                                      # arrête tout (les données sont conservées)
```

La première construction prend 10 à 15 minutes (téléchargement des dépendances) ; les suivantes sont bien plus rapides.
Chaque microservice a son `Dockerfile` ; [docker-compose.yml](docker-compose.yml) les relie aux bases de données et à
RabbitMQ. Les adresses sont les mêmes dans les deux modes. Pour changer un réglage (`JWT_SECRET`, `MAIL_HOST`,
`GOOGLE_CLIENT_ID`...), copier [.env.example](.env.example) en `.env` à la racine et le compléter : il est lu dans les deux
modes, jamais envoyé sur Git ni copié dans une image.

| Adresse | Rôle |
| :--- | :--- |
| http://localhost:8080/index.html | Application web et toutes les API, à travers l'[API Gateway](Backend/api-gateway/README.md) |
| http://localhost:8025 | E-mails envoyés par la plateforme, dont les codes de vérification |
| http://localhost:8761 | Eureka |
| http://localhost:15672 | RabbitMQ (`guest` / `guest`) |

Compte administrateur : voir [demo-accounts.md](Backend/gamification-service/demo/demo-accounts.md). Journaux : `logs/`.

### Tester les communications entre services

```bash
python3 tests/test_communications.py            # REST et RabbitMQ, l'application étant démarrée
python3 tests/test_communications.py --pannes   # arrête aussi RabbitMQ un moment et vérifie le rattrapage
```

### Intégration continue : Jenkins et SonarQube

```bash
./stop-all.sh            # conseillé avec 8 Go de mémoire
./ci/start-ci.sh         # SonarQube puis Jenkins, déjà configurés
docker compose -f ci/docker-compose.yml stop
```

- Jenkins : http://localhost:8090, tâche `skillquest`. SonarQube : http://localhost:9000.
- Utilisateur `admin` ; les mots de passe sont générés dans `ci/.env`, qui n'est jamais envoyé sur Git.
- Jenkins lit les **commits** de la branche courante du dépôt local ([Jenkinsfile](Jenkinsfile)) : une modification non
  commitée n'est pas testée. Il cherche de nouveaux commits toutes les 15 minutes.
- Le pipeline s'arrête si un test échoue ou si le Quality Gate de SonarQube est refusé. Il construit ensuite une image
  Docker par microservice (`skillquest/<service>`) et vérifie que celle d'Eureka démarre.
- SonarQube analyse trois projets : Java, JavaScript et Docker (Dockerfiles, docker-compose, fichiers de `ci/` ;
  [sonar-docker.properties](sonar-docker.properties)).
- Jenkins utilise le Docker de la machine pour construire les images : un job Jenkins peut donc contrôler tous les
  conteneurs du PC. Ne pas rendre Jenkins accessible depuis le réseau.
- Le Quality Gate « SkillQuest » est défini dans [ci/quality-gate.py](ci/quality-gate.py). Après une modification des
  seuils : `python3 ci/quality-gate.py`. Ils s'appliquent à l'analyse suivante.

| Le pipeline est refusé si… | Nouveau code | Tout le code |
|---|---|---|
| Couverture par les tests | < 80 % | < 70 % |
| Code dupliqué | > 3 % | > 6 % |
| Problèmes | au moins 1 nouveau | au moins 1 bloquant |
| Points de sécurité sensibles | non vérifiés | – |
| Note de maintenabilité | – | moins bonne que A |

SonarQube ignore la couverture et la duplication du nouveau code quand il compte moins de 20 lignes.

---

## 📁 Structure du Dépôt

Conforme aux directives du cours :

```text
├── Backend/
│   ├── api-gateway/                      # Point d'entrée unique (port 8080)
│   ├── auth-service/                     # Service Commun (JWT / Sécurité)
│   ├── course-service/                   # Microservice 1 (Cours & Contenu)
│   ├── code-execution-service/           # Microservice 2 (Sandbox de code)
│   ├── gamification-service/             # Microservice 3 (Badges & Certificats)
│   ├── job-board-service/                # Microservice 4 (Recrutement & Matching)
│   ├── community-service/                # Microservice 5 (Entraide & Peer-Review)
│   ├── notification-service/             # Microservice 6 (Alertes & WebSockets, port 8087)
│   ├── job-notification-service/         # E-mails du Job Board (Node.js, port 8088)
│   └── eureka-server/                    # Découverte de services (port 8761)
├── Frontend/                             # Application cliente (SPA Web)
├── Documentation/
│   ├── Presentation/                     # Support de présentation (Séance 4)
│   ├── Diagrams/                         # Diagrammes d'architecture et de conception
│   └── Architecture.md                   # Description complète de l'architecture
├── ci/                                   # Jenkins et SonarQube (docker compose)
├── docker/                               # Base initiale et liste des services conteneurisés
├── docker-compose.yml                    # Infrastructure et microservices (profil « app »)
├── tests/                                # Tests des communications entre services
├── Jenkinsfile                           # Pipeline d'intégration continue
├── .gitignore                            # Fichiers ignorés par Git
└── README.md                             # Présentation générale du projet
```
