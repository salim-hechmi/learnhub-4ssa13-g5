# =====================================================================
#  LearnHub - course-service (Nawres Soua) - image Docker
#  Build : docker build -t <dockerhub-user>/learnhub-course-service:1.0 .
#  Multi-stage : Maven compile le jar, seule une JRE légère est gardée à l'exécution.
# =====================================================================

# ---------- Étape 1 : build ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q clean package -DskipTests

# ---------- Étape 2 : exécution ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
# Utilisateur non-root
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/target/course-service-*.jar app.jar
USER spring
EXPOSE 8082
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD wget -qO- http://localhost:8082/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
