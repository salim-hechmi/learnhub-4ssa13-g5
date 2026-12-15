# =====================================================================
#  marketplace-service : commandes, paiements et factures (Selim Hechmi)
#  Image : dybala10/learnhub-marketplace-service    (port interne 8085)
#  Build multi-étapes : Maven compile le JAR, puis seule une JRE légère l'exécute.
# =====================================================================

# ---------- Étape 1 : compilation ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
# Cache Maven partagé entre les builds (BuildKit) : les dépendances ne sont téléchargées qu'une fois
RUN --mount=type=cache,target=/root/.m2 mvn -q -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -q -B clean package -DskipTests \
 && cp target/*.jar app.jar && rm -f target/*.original

# ---------- Étape 2 : exécution ----------
FROM eclipse-temurin:17-jre-alpine
LABEL org.opencontainers.image.title="learnhub-marketplace-service" \
      org.opencontainers.image.description="LearnHub - commandes, paiements et factures (Selim Hechmi)" \
      org.opencontainers.image.vendor="ESPRIT 4SSA13 - Groupe G5"
RUN addgroup -S learnhub && adduser -S learnhub -G learnhub \
 && mkdir -p /app/logs && chown -R learnhub:learnhub /app
WORKDIR /app
COPY --from=build --chown=learnhub:learnhub /build/app.jar app.jar
USER learnhub
# Les journaux vont dans /app/logs : dossier monté sur un volume Docker
ENV SERVER_PORT=8085 \
    LOGGING_FILE_NAME=/app/logs/marketplace-service.log \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
VOLUME /app/logs
EXPOSE 8085
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=12 \
  CMD wget -qO- http://localhost:${SERVER_PORT}/actuator/health | grep -q '^{"status":"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
