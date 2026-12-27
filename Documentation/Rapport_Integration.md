# Rapport d'intégration – SkillQuest

**Date :** 26 décembre 2026 · **Branche :** `integration-fix` (créée à partir de `integration`)

## 1. Résultat

Les branches `auth-service`, `gamification` et `job` sont fusionnées avec `integration`. Tous les services existants
démarrent ensemble et le parcours complet fonctionne : inscription, quiz, badge, certificat, offre, candidature,
entretien, décision, avec les e-mails et les notifications.

| Vérification | Résultat |
| :--- | :--- |
| Tests automatisés | 395 réussis, 0 échec (auth 28, gamification 73, job-board 202, notification 14, Node 78) |
| API d'`auth-service` | 64 contrôles sur 64 réussis |
| Communications REST et RabbitMQ (`tests/test_communications.py --pannes`) | 15 contrôles sur 15 réussis, panne de RabbitMQ comprise |
| Pipeline Jenkins | Réussi ; il s'arrête bien quand un test échoue |
| SonarQube | Quality Gate accepté ; aucun problème ouvert ; couverture 76 % (Java) et 87 % (service Node, pages web exclues) |
| Application entière dans Docker (`./start-all.sh --docker`) | 6 images ; mêmes contrôles réussis (communications, parcours complet, Chrome) |
| Parcours complet entre services (API) | 41 contrôles sur 41 réussis, à partir de bases vides |
| Pages dans Chrome | Tous les comportements testés sont corrects ; seule erreur console : `favicon.ico` absent |

La connexion Google / GitHub réelle et l'envoi vers de vraies boîtes mail n'ont **pas** été testés : ils demandent des
identifiants. Le retour OAuth a été simulé et les e-mails ont été vérifiés dans une boîte de test (Mailpit).

## 2. Conflits résolus

| Branche | Conflits | Résolution |
| :--- | :--- | :--- |
| `auth-service` | 6 pages HTML | Version d'`integration` gardée : elle contenait déjà tout le code Java de la branche |
| `gamification` | 2 classes Java, 4 pages HTML | Version d'`integration` gardée : même code, plus les statistiques de quiz |
| `job` | 3 pages HTML | Nouveaux tableaux de bord gardés ; pages complètes du Job Board conservées à part |
| `job` | Deux `notification-service` dans le même dossier et sur le port 8087 (non signalé par Git) | Les deux sont gardés, car ils traitent des événements différents |

- Le service de notification Node.js est maintenant dans `Backend/job-notification-service` (port **8088**).
- Les pages du Job Board (carte, compétences manquantes, vivier de talents, agenda) sont `jobs-student.html` et
  `jobs-recruiter.html`, accessibles depuis les tableaux de bord.

## 3. Bugs corrigés

### Sécurité

| Problème | Correction |
| :--- | :--- |
| N'importe qui pouvait s'inscrire comme **administrateur** | Rôle refusé à l'inscription ; l'administrateur est créé au démarrage (`ADMIN_EMAIL`, `ADMIN_PASSWORD`) |
| `POST /api/auth/social` donnait un jeton pour **le compte de n'importe qui**, à partir de son e-mail | Route fermée par défaut (`DEMO_ENDPOINTS_ENABLED`) |
| `POST /api/auth/simulate/abuse-reported` permettait à un anonyme de suspendre un compte | Même protection |
| Codes à 6 chiffres devinables par essais illimités | Blocage de 15 minutes après 5 erreurs |
| Limites de connexion contournables avec un faux en-tête `X-Forwarded-For` | En-tête ignoré, sauf configuration explicite derrière une gateway |
| Anciennes sessions toujours valides après un changement de mot de passe | Sessions révoquées |
| La page d'accueil acceptait une session envoyée par un autre site (`postMessage`) | Origine vérifiée |

### Fonctionnement

| Problème | Correction |
| :--- | :--- |
| Après 15 minutes, le tableau de bord étudiant renouvelait le jeton plusieurs fois en parallèle, ce qui fermait la session | Un seul renouvellement à la fois (`session.js`) |
| Pages quiz et administration bloquées après 15 minutes ; page d'accueil qui déconnectait | Renouvellement automatique partout |
| Connexion Google / GitHub perdue pour les étudiants au retour | Session lue par toutes les pages |
| Google / GitHub non configuré : redirection vers une page d'erreur | Message clair |
| La déconnexion ne révoquait pas les jetons (étudiant, administrateur, accueil) | Révocation côté serveur |
| Lien « réinitialiser mon mot de passe » de l'e-mail sans effet | Le lien ouvre le formulaire prérempli |
| Bouton « Candidatures » cassé si le titre contient une apostrophe (« Chef d'équipe ») | Titre correctement échappé |
| Position choisie sur la carte par le recruteur jamais enregistrée | Enregistrée par `job-board-service` |
| Suivi de candidature en retard d'une étape (« Décision » jamais atteinte) | Étapes corrigées |
| Pages Job Board affichant des données fictives (450 XP, faux cours) | Données fictives masquées |

### auth-service (seconde passe)

| Problème | Correction |
| :--- | :--- |
| RabbitMQ simulé en mémoire | Vraie publication de `auth.user.registered`, vraie consommation de `community.user.reported`, file d'erreurs |
| `gamification-service` ou RabbitMQ arrêté pendant une inscription : profil ou événement perdu | Conservé en base et renvoyé toutes les 30 secondes |
| Jeton toujours accepté par les autres services après la déconnexion | Révocation annoncée par RabbitMQ, appliquée par les 4 services |
| 5 erreurs sur un compte bloquaient tous les utilisateurs de la même adresse IP | Limite par compte ; limite par IP beaucoup plus large |
| Résumé d'un utilisateur, e-mail compris, lisible par tous | Jeton ou clé interne obligatoire ; e-mail réservé aux rôles autorisés |
| Un même jeton de renouvellement utilisable plusieurs fois en parallèle | Un seul usage garanti |
| Jetons de renouvellement en clair dans la base | Stockés hachés (les sessions ouvertes avant la mise à jour doivent se reconnecter) |
| Inscriptions simultanées : erreur 500 | Une seule réussit, les autres reçoivent 409 |
| Nom trop long : erreur 500 affichant du SQL | Erreur 400 avec un message clair |
| Certaines réponses révélaient si une adresse e-mail avait un compte | Réponse identique (vérification et mot de passe oublié) |
| L'API acceptait les appels de n'importe quel site web | Liste de sites autorisés (`CORS_ALLOWED_ORIGINS`) |

## 4. Lancer le projet

```bash
./start-all.sh     # démarrer
./stop-all.sh      # arrêter
```

| Service | Port |
| :--- | :--- |
| **API Gateway : application web et toutes les API** | **8080** |
| auth-service | 8081 |
| gamification-service | 8084 |
| job-board-service | 8085 |
| notification-service (Spring Boot) | 8087 |
| job-notification-service (Node.js) | 8088 |
| eureka-server | 8761 |
| Boîte mail de test (Mailpit) | 8025 |
| RabbitMQ (interface) | 15672 |

## 5. Ce qui reste à faire

**Pas encore développé** (dossiers contenant seulement un README) : `course-service`,
`code-execution-service`, `community-service`. Un petit serveur de démonstration remplace `course-service` (port 8082).

**Limites connues, non corrigées :**

1. Le classement public de `gamification-service` donne les identifiants des joueurs.
2. Le secret JWT, la clé interne et les mots de passe de développement sont dans le dépôt : à remplacer avant toute mise en
   ligne (`JWT_SECRET`, `INTERNAL_API_KEY`).
3. La liste des jetons révoqués est en mémoire : si un service redémarre, un jeton révoqué juste avant y redevient valable
   jusqu'à son expiration (15 minutes au plus).
4. Aucun certificat ne peut être délivré en usage réel : seul `course-service`, pas encore développé, peut annoncer la
   fin d'un cours (`course.completed`).
5. La connexion Google / GitHub et l'envoi par un vrai serveur SMTP n'ont pas été testés : ils demandent des
   identifiants personnels.
6. Personne n'émet encore `UserReportedAbuseEvent` : `community-service` n'est pas développé. La réception a été testée avec
   des messages publiés à la main.
7. Les 24 problèmes signalés par SonarQube sont traités. Deux alertes sont justifiées dans le code au lieu d'être
   corrigées : CSRF désactivé dans auth-service (API sans cookie de session) et SMTP sans TLS vers le serveur local.

**Corrigé le 27 décembre 2026 :** les 5 microservices sont inscrits dans Eureka ; `direct-email` exige la clé interne
(`X-Internal-Key`) ; une cloche affiche les notifications sur toutes les pages ; le recruteur reçoit un e-mail pour chaque
candidature et pour chaque décision de l'administrateur ; il peut modifier, fermer et rouvrir ses offres (une offre modifiée
repasse en validation) ; les pages web n'existent plus que dans `Frontend/`.

**Ajouté le 27 décembre 2026 :** l'[API Gateway](../Backend/api-gateway/README.md), point d'entrée unique sur le port 8080. Les
pages web n'appellent plus qu'elle. Pour Google et GitHub, l'adresse de retour à déclarer devient
`http://localhost:8080/api/auth/oauth/<google ou github>/callback`.
