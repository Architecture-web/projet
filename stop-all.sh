#!/usr/bin/env bash
# Arrête les services lancés par start-all.sh, puis l'infrastructure (les données sont conservées).
cd "$(dirname "$0")"
for f in logs/pids/*.pid; do
  [[ -e "$f" ]] || continue
  pid=$(cat "$f")
  # Vérifie que le PID est bien l'un de nos services avant de l'arrêter
  if tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null | grep -q 'Backend/'; then kill "$pid" && echo "arrêté : $(basename "$f" .pid)"; fi
  rm -f "$f"
done
docker compose --profile app stop
