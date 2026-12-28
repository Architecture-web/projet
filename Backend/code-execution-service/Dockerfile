# Étape 1 : compilation (les dépendances ne sont retéléchargées que si pom.xml change)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
RUN mvn -B -ntp -Dmaven.test.skip=true package

# Étape 2 : exécution, avec Java seul et un utilisateur sans privilèges
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
# Client Docker : chaque code soumis s'exécute dans son propre conteneur (voir docker-compose.yml)
RUN apk add --no-cache docker-cli
RUN addgroup -S skillquest && adduser -S -G skillquest skillquest
# Codes en attente d'exécution, partagés avec ces conteneurs par un volume
RUN mkdir /sandbox && chown skillquest:skillquest /sandbox
COPY --from=build /app/target/code-execution-service-1.0.0.jar app.jar
USER skillquest
EXPOSE 8083
HEALTHCHECK --interval=5s --timeout=3s --start-period=120s --retries=5 \
  CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:8083/actuator/health"]
ENTRYPOINT ["java", "-jar", "app.jar"]
