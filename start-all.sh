#!/usr/bin/env bash
# Démarre l'infrastructure Docker puis tous les services SkillQuest. Journaux : logs/<service>.log
#   ./start-all.sh           démarre (compile seulement si un jar manque)
#   ./start-all.sh --build   recompile d'abord les services Java
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p logs/pids

docker compose up -d --wait

# E-mails vers Mailpit par défaut ; définir MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD pour un vrai SMTP.
export MAIL_HOST="${MAIL_HOST:-localhost}" MAIL_PORT="${MAIL_PORT:-1025}"
export MAIL_USERNAME="${MAIL_USERNAME:-dev@skillquest.local}" MAIL_PASSWORD="${MAIL_PASSWORD:-dev}"
# Compte administrateur de démonstration, créé au premier démarrage
export ADMIN_EMAIL="${ADMIN_EMAIL:-admin.demo@esprit.tn}" ADMIN_PASSWORD="${ADMIN_PASSWORD:-AdminDemo2026!}"
MONGO="mongodb://root:rootpassword@localhost:27017"

wait_http() { # nom url
  for _ in $(seq 90); do
    if curl -fs -o /dev/null "$2"; then echo "  OK    $1"; return; fi
    if ! kill -0 "$(cat "logs/pids/$1.pid")" 2>/dev/null; then break; fi
    sleep 1
  done
  echo "  ÉCHEC $1 : voir logs/$1.log" >&2; exit 1
}
launch() { # nom url commande...
  local name=$1 url=$2; shift 2
  if curl -fs -o /dev/null "$url"; then echo "  déjà démarré : $name"; return; fi
  nohup "$@" > "logs/$name.log" 2>&1 &
  echo $! > "logs/pids/$name.pid"
  wait_http "$name" "$url"
}
java_service() { # nom url [VAR=valeur...]
  local name=$1 url=$2 dir="Backend/$1"; shift 2
  if [[ "$BUILD" == 1 || ! -f "$dir/target/$name-1.0.0.jar" ]]; then (cd "$dir" && mvn -q -B -DskipTests package); fi
  launch "$name" "$url" env "$@" java -Xmx256m -jar "$dir/target/$name-1.0.0.jar"
}

BUILD=0; [[ "${1:-}" == "--build" ]] && BUILD=1

java_service eureka-server http://localhost:8761/actuator/health
# course-service n'est pas encore développé : un petit serveur de démonstration le remplace
launch fake-course-service http://localhost:8082/api/courses/1 node Backend/gamification-service/demo/fake-course-service.js
java_service gamification-service http://localhost:8084/actuator/health
java_service auth-service http://localhost:8081/index.html
java_service job-board-service http://localhost:8085/actuator/health
java_service notification-service http://localhost:8087/actuator/health \
  MONGODB_URI="$MONGO/skillquest_notifications?authSource=admin"
[[ -d Backend/job-notification-service/node_modules ]] || (cd Backend/job-notification-service && npm ci --silent)
launch job-notification-service http://localhost:8088/health env \
  MONGODB_URI="$MONGO/skillquest_job_notifications?authSource=admin" \
  SMTP_HOST="${SMTP_HOST:-localhost}" SMTP_PORT="${SMTP_PORT:-1025}" \
  node Backend/job-notification-service/src/index.js

cat <<T

SkillQuest est démarré :
  Application : http://localhost:8081/index.html
  Admin       : $ADMIN_EMAIL (mot de passe : ADMIN_PASSWORD dans start-all.sh)
  E-mails     : http://localhost:8025   (codes de vérification)
  Eureka      : http://localhost:8761
  Arrêter     : ./stop-all.sh
T
