# ==============================================================================
# Study Hub Backend — Production Multi-Stage Dockerfile (Java 25 + Spring Boot 4)
# ==============================================================================

FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Leverage Docker layer cache for Gradle wrapper and dependencies
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew dependencies --no-daemon || true

# Copy sources & seed resources, then build executable bootJar
COPY src ./src
RUN ./gradlew bootJar --no-daemon -x test

# ------------------------------------------------------------------------------
# Runtime Stage — Minimal JRE with non-root user and healthcheck tooling
# ------------------------------------------------------------------------------
FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system studyhub \
    && useradd --system --gid studyhub --home /app studyhub

COPY --from=build /app/build/libs/study-hub.jar /app/study-hub.jar
RUN chown -R studyhub:studyhub /app

USER studyhub
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:+UseG1GC -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=5 \
    CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/study-hub.jar"]
