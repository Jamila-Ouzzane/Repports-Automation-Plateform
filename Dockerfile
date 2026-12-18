# Image of the reporting platform.
#   docker build -t reporting .
#   docker compose up -d          (with PostgreSQL and Mailpit, see docker-compose.yml)

# --- Build ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# Download the dependencies first, so they are cached when only the code changes
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/reporting-*.jar app.jar

# --- Run ---
FROM eclipse-temurin:21-jre
# Fonts for the charts of the PDF reports; curl for the health check
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core curl \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --create-home --uid 1001 reporting
WORKDIR /app
COPY --from=build /build/app.jar app.jar
# Generated report files (app.reports.storage-dir): keep this volume, back it up with the database
RUN mkdir -p /app/data/reports && chown -R reporting /app/data
USER reporting
VOLUME /app/data

ENV SPRING_PROFILES_ACTIVE=prod \
    APP_REPORTS_DIR=/app/data/reports \
    JAVA_TOOL_OPTIONS="-Djava.awt.headless=true -XX:MaxRAMPercentage=75"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD curl -fs http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
