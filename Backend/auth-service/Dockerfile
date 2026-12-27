# Étape 1 : compilation (les dépendances ne sont retéléchargées que si pom.xml change)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
# Pages web : contexte de construction supplémentaire « frontend » (dossier Frontend/ du projet)
COPY --from=frontend . /Frontend
RUN mvn -B -ntp -Dmaven.test.skip=true package

# Étape 2 : exécution, avec Java seul et un utilisateur sans privilèges
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S skillquest && adduser -S -G skillquest skillquest
COPY --from=build /app/target/auth-service-1.0.0.jar app.jar
USER skillquest
EXPOSE 8081
HEALTHCHECK --interval=5s --timeout=3s --start-period=120s --retries=5 \
  CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:8081/index.html"]
ENTRYPOINT ["java", "-jar", "app.jar"]
