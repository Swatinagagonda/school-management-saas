# The backend's container for the test site (owner, 2026-12-25): built from the source by Render.
# Stage 1 builds the jar with Maven; stage 2 runs it on a small Java runtime.

# Uses the project's own Maven wrapper (Maven 3.9.16), the same one that builds on the owner's computer.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn ./.mvn
COPY mvnw pom.xml ./
COPY src ./src
RUN sh ./mvnw -B -ntp -DskipTests package && cp target/*.jar /app.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
# Uploaded files (logos, photos) live here. On a free plan this folder is wiped when the server restarts.
RUN mkdir -p /app/data/files && useradd --system --uid 10001 app && chown -R app /app
USER app
COPY --from=build /app.jar /app/app.jar
ENV SERVER_PORT=8080 FILE_STORAGE_DIR=/app/data/files
EXPOSE 8080
# Small memory, to fit a 512 MB free server.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-Xss512k", "-jar", "/app/app.jar"]
