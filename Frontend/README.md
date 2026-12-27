# Frontend SkillQuest – Landing Page & Web Client

Ce dossier contient l'interface Web client de la plateforme **SkillQuest**, contenue dans `auth-service` et ouverte à travers l'API Gateway : http://localhost:8080/index.html.

## 🚀 Architecture des Pages & Tableaux de Bord
- **`index.html` (Landing Page & Portails d'Authentification) :**
  - Catalogue de cours et aperçu sandbox d'exécution de code Docker.
  - Modales d'inscription (`POST /api/auth/register`) et connexion classique (`POST /api/auth/login`).
  - **Google / GitHub :** redirection vers le fournisseur, seulement si ses identifiants sont configurés dans `auth-service`.
  - **Mot de passe oublié & réinitialisation :** code à 6 chiffres reçu par e-mail, valable 15 minutes.

- **`dashboard-student.html` (Espace Étudiant) :**
  - Tableau de bord complet : progression sur les cours d'algorithmique et microservices.
  - Métriques gamifiées (XP, niveau, badges Docker & Java, classement).
  - Vues des entreprises ayant consulté les soumissions de code validées.
  - Accès direct à la sandbox et protection de session par token JWT.

- **`dashboard-recruiter.html` (Portail Entreprises & Recruteurs) :**
  - Vivier de développeurs qualifiés par leurs résultats de code en temps réel sur Docker.
  - Fiches candidats avec score sandbox, pile technique (Java, Go, Python, Spring, PostgreSQL) et bouton de contact/invitation.
  - Gestion des épreuves techniques et statistiques de recrutement.

- **`dashboard-admin.html`**, **`quiz.html`** : administration et mini-jeu de quiz.
- **`jobs-student.html`**, **`jobs-recruiter.html`** : Job Board complet (carte, compétences manquantes, vivier de talents, agenda).
- **`session.js`** : session commune à toutes les pages (renouvellement du jeton, déconnexion).

> Ces fichiers n'existent qu'ici : ils sont ajoutés à `auth-service` pendant sa compilation. Après une modification :
> `./stop-all.sh` puis `./start-all.sh --build` (ou `./start-all.sh --docker`).

## 💻 Comment Lancer la Landing Page
Vous pouvez ouvrir directement le fichier `index.html` dans votre navigateur ou démarrer un serveur web local léger :

```bash
# Option 1 : Avec Python
cd Frontend
python3 -m http.server 3000

# Option 2 : Avec npx serve (si Node.js disponible)
npx serve Frontend -p 3000
```

Accédez ensuite à : `http://localhost:3000` (ou double-cliquez sur `Frontend/index.html`).
