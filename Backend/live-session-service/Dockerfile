# =====================================================================
#  live-session-service : séances live, inscriptions et mentorat
#  Image : learnhub-live-session-service (port interne 8088)
#  Build multi-étapes : Maven compile le JAR, puis seule une JRE légère l'exécute.
# =====================================================================

# ---------- Étape 1 : compilation ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -q -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -q -B clean package -DskipTests \
 && cp target/*.jar app.jar && rm -f target/*.original

# ---------- Étape 2 : exécution ----------
FROM eclipse-temurin:17-jre-alpine
LABEL org.opencontainers.image.title="learnhub-live-session-service" \
      org.opencontainers.image.description="LearnHub - séances live et mentorat" \
      org.opencontainers.image.vendor="ESPRIT 4SSA13 - Groupe G5"
RUN addgroup -S learnhub && adduser -S learnhub -G learnhub \
 && mkdir -p /app/logs && chown -R learnhub:learnhub /app
WORKDIR /app
COPY --from=build --chown=learnhub:learnhub /build/app.jar app.jar
USER learnhub
ENV SERVER_PORT=8088 \
    LOGGING_FILE_NAME=/app/logs/live-session-service.log \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
VOLUME /app/logs
EXPOSE 8088
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=12 \
  CMD wget -qO- http://localhost:${SERVER_PORT}/actuator/health | grep -q '^{"status":"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
