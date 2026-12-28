#!/usr/bin/env bash
# Démarre l'infrastructure Docker puis tous les services SkillQuest. Journaux : logs/<service>.log
#   ./start-all.sh           démarre (compile seulement si un jar manque)
#   ./start-all.sh --build   recompile d'abord les services Java
#   ./start-all.sh --docker  tout dans Docker : construit les images puis démarre (ni Java ni Maven nécessaires)
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p logs/pids
# Réglages personnels, facultatifs (voir .env.example)
if [[ -f .env ]]; then set -a; source ./.env; set +a; fi

summary() {
  cat <<T

SkillQuest est démarré :
  Application : http://localhost:8080/index.html
  Admin       : ${ADMIN_EMAIL:-admin.demo@esprit.tn} (mot de passe : ADMIN_PASSWORD dans .env, sinon dans $1)
  E-mails     : http://localhost:8025   (codes de vérification)
  Eureka      : http://localhost:8761
  Arrêter     : ./stop-all.sh
T
}

# docker/postgres-init.sql ne s'exécute qu'à la création du volume : ajoute les bases si le volume existait déjà
ensure_db() {
  docker compose exec -T postgres psql -U postgres -tAc "SELECT 1 FROM pg_database WHERE datname='$1'" | grep -q 1 \
    || docker compose exec -T postgres createdb -U postgres "$1"
}
ensure_extra_dbs() {
  ensure_db skillquest_submissions
  ensure_db skillquest_mentorship
}

if [[ "${1:-}" == "--docker" ]]; then
  if compgen -G "logs/pids/*.pid" > /dev/null; then
    echo "Des services tournent déjà sur la machine : lancer d'abord ./stop-all.sh" >&2; exit 1
  fi
  # Une image à la fois : huit compilations Maven en parallèle satureraient la mémoire
  for service in $(docker/app-services.sh); do
    echo "Image $service..."
    docker compose --profile app build --quiet "$service"
  done
  docker compose up -d --wait postgres
  ensure_extra_dbs
  docker compose --profile app up -d --wait
  summary docker-compose.yml
  exit
fi

docker compose up -d --wait
ensure_extra_dbs

# E-mails vers Mailpit par défaut ; définir MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD pour un vrai SMTP.
export MAIL_HOST="${MAIL_HOST:-localhost}" MAIL_PORT="${MAIL_PORT:-1025}"
export MAIL_USERNAME="${MAIL_USERNAME:-dev@skillquest.local}" MAIL_PASSWORD="${MAIL_PASSWORD:-dev}"
# Compte administrateur de démonstration, créé au premier démarrage
export ADMIN_EMAIL="${ADMIN_EMAIL:-admin.demo@esprit.tn}" ADMIN_PASSWORD="${ADMIN_PASSWORD:-AdminDemo2026!}"
# Adresse annoncée à Eureka : reste valable si l'ordinateur change de réseau Wi-Fi
export EUREKA_INSTANCE_IPADDRESS=127.0.0.1
# Ports de l'infrastructure, modifiables dans .env s'ils sont déjà pris sur la machine
MONGO="mongodb://root:rootpassword@localhost:${MONGO_PORT:-27017}"
POSTGRES="jdbc:postgresql://localhost:${SKILLQUEST_DB_PORT:-5432}"
export RABBITMQ_PORT="${RABBITMQ_PORT:-5672}"
export RABBITMQ_URI="${RABBITMQ_URI:-amqp://guest:guest@localhost:$RABBITMQ_PORT}"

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
java_service course-service http://localhost:8082/actuator/health \
  MONGODB_URI="$MONGO/skillquest_courses?authSource=admin"
# Exécute le code des étudiants dans des conteneurs Docker
java_service code-execution-service http://localhost:8083/actuator/health DB_URL="$POSTGRES/skillquest_submissions"
java_service gamification-service http://localhost:8084/actuator/health DB_URL="$POSTGRES/skillquest_gamification"
# L'adresse du client est transmise par la gateway (limite de connexions par adresse)
java_service auth-service http://localhost:8081/index.html SPRING_DATASOURCE_URL="$POSTGRES/skillquest_auth" \
  FORWARD_HEADERS_STRATEGY=native
java_service job-board-service http://localhost:8085/actuator/health \
  MONGODB_URI="$MONGO/skillquest_jobs?authSource=admin"
java_service community-service http://localhost:8086/actuator/health \
  MONGODB_URI="$MONGO/skillquest_community?authSource=admin"
java_service mentorship-service http://localhost:8089/actuator/health DB_URL="$POSTGRES/skillquest_mentorship"
java_service notification-service http://localhost:8087/actuator/health \
  MONGODB_URI="$MONGO/skillquest_notifications?authSource=admin"
[[ -d Backend/job-notification-service/node_modules ]] || (cd Backend/job-notification-service && npm ci --silent)
launch job-notification-service http://localhost:8088/health env \
  MONGODB_URI="$MONGO/skillquest_job_notifications?authSource=admin" \
  SMTP_HOST="${SMTP_HOST:-localhost}" SMTP_PORT="${SMTP_PORT:-1025}" \
  node Backend/job-notification-service/src/index.js
# Point d'entrée unique, démarré en dernier
java_service api-gateway http://localhost:8080/actuator/health

summary start-all.sh
