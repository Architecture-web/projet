#!/usr/bin/env bash
# Liste les microservices qui ont un Dockerfile, un par ligne (utilisé par start-all.sh et Jenkins).
cd "$(dirname "$0")/../Backend" && for file in */Dockerfile; do dirname "$file"; done
