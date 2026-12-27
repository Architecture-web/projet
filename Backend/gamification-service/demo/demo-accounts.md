# Comptes de démonstration (développement local uniquement)

L'administrateur est créé au démarrage d'auth-service à partir de `ADMIN_EMAIL` et `ADMIN_PASSWORD` (définis par
`start-all.sh`) : le rôle administrateur est refusé à l'inscription. L'étudiant se crée via `POST /api/auth/register`,
puis se valide avec le code reçu par e-mail (Mailpit : http://localhost:8025).
Ne jamais réutiliser ces valeurs en production.

| Rôle | E-mail | Mot de passe |
| :--- | :--- | :--- |
| Administrateur | `admin.demo@esprit.tn` | `AdminDemo2026!` |
| Étudiant (test) | `etudiant.test@esprit.tn` | `secret123` |

Connexion : http://localhost:8080/index.html → « Connexion ». L'administrateur est redirigé vers
`dashboard-admin.html`, l'étudiant vers `dashboard-student.html`.
