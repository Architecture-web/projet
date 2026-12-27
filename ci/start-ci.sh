#!/usr/bin/env bash
# Démarre SonarQube puis Jenkins, déjà configurés. Mots de passe et jeton : ci/.env (créé au premier lancement).
#   GIT_BRANCH_TO_BUILD=ma-branche ./ci/start-ci.sh     (par défaut : la branche courante)
#   REPO_PATH=/chemin/vers/un/clone ./ci/start-ci.sh       (par défaut : ce dépôt)
#   Arrêter : docker compose -f ci/docker-compose.yml stop
set -euo pipefail
cd "$(dirname "$0")"
SONAR=http://localhost:9000

touch .env && chmod 600 .env
# shellcheck disable=SC1091
source .env
password() { echo "Sq-$(od -An -N12 -tx1 /dev/urandom | tr -d ' \n')-A1"; }
save() { echo "$1=$2" >> .env; export "$1=$2"; }
[[ -n "${JENKINS_ADMIN_PASSWORD:-}" ]] || save JENKINS_ADMIN_PASSWORD "$(password)"
[[ -n "${SONAR_ADMIN_PASSWORD:-}" ]] || save SONAR_ADMIN_PASSWORD "$(password)"
export GIT_BRANCH_TO_BUILD="${GIT_BRANCH_TO_BUILD:-$(git branch --show-current)}"

# Groupe autorisé à utiliser Docker, pour que Jenkins puisse construire les images
DOCKER_GID=$(stat -c %g /var/run/docker.sock)
export DOCKER_GID

docker compose up -d sonarqube
echo "Démarrage de SonarQube (une à trois minutes)..."
for _ in $(seq 120); do
  status=$(curl -fs "$SONAR/api/system/status" || true)
  [[ "$status" == *'"UP"'* ]] && break
  sleep 3
done
[[ "$status" == *'"UP"'* ]] || { echo "SonarQube ne démarre pas : docker compose -f ci/docker-compose.yml logs sonarqube" >&2; exit 1; }

if [[ -z "${SONAR_TOKEN:-}" ]]; then
  # Premier lancement : remplace admin/admin, crée le jeton d'analyse et le webhook du Quality Gate
  curl -fsS -u admin:admin -X POST "$SONAR/api/users/change_password" \
    --data-urlencode login=admin --data-urlencode previousPassword=admin --data-urlencode "password=$SONAR_ADMIN_PASSWORD"
  curl -fsS -o /dev/null -u "admin:$SONAR_ADMIN_PASSWORD" -X POST "$SONAR/api/webhooks/create" \
    --data-urlencode name=Jenkins --data-urlencode url=http://jenkins:8080/sonarqube-webhook/
  token=$(curl -fsS -u "admin:$SONAR_ADMIN_PASSWORD" -X POST "$SONAR/api/user_tokens/generate" \
    --data-urlencode "name=jenkins-$(date +%s)" --data-urlencode type=GLOBAL_ANALYSIS_TOKEN | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
  [[ -n "$token" ]] || { echo "Jeton SonarQube non créé" >&2; exit 1; }
  save SONAR_TOKEN "$token"
fi

# SonarQube refuse les webhooks vers les adresses privées : seul le réseau de cette pile est autorisé
subnet=$(docker network inspect skillquest-ci_default --format '{{(index .IPAM.Config 0).Subnet}}')
curl -fsS -u "admin:$SONAR_ADMIN_PASSWORD" -X POST "$SONAR/api/settings/set" \
  --data-urlencode key=sonar.validateWebhooks.allowedAddresses --data-urlencode "values=$subnet"

# Seuils de qualité du projet, contrôlés par le pipeline
python3 quality-gate.py

docker compose up -d --build
echo "Démarrage de Jenkins..."
for _ in $(seq 60); do curl -fs -o /dev/null http://localhost:8090/login && break; sleep 3; done
curl -fs -o /dev/null http://localhost:8090/login || { echo "Jenkins ne démarre pas : docker compose -f ci/docker-compose.yml logs jenkins" >&2; exit 1; }

cat <<T
  Jenkins   : http://localhost:8090   (admin, mot de passe JENKINS_ADMIN_PASSWORD dans ci/.env)
  SonarQube : http://localhost:9000   (admin, mot de passe SONAR_ADMIN_PASSWORD dans ci/.env)
  Branche   : $GIT_BRANCH_TO_BUILD (seuls les commits sont vus par Jenkins)
T
