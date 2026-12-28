# The backend's container for the test site (owner, 2026-12-25): built from the source by Render.
# Stage 1 builds the jar with Maven; stage 2 runs it on a small Java runtime.

# Uses the project's own Maven wrapper (Maven 3.9.16), the same one that builds on the owner's computer.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn ./.mvn
COPY mvnw pom.xml docker-maven-settings.xml ./
COPY src ./src
# Maven itself and the libraries come from Google's copy of Maven Central (the main one answers 429 to Render).
ENV MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2
# Downloads are retried; if some still fail, a second run fetches only what is missing.
RUN MVN="sh ./mvnw -B -ntp -s docker-maven-settings.xml -Daether.connector.http.retryHandler.count=5 -DskipTests package" \
    && ($MVN || $MVN) && cp target/*.jar /app.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
# Uploaded files (logos, photos) live here. On a free plan this folder is wiped when the server restarts.
RUN mkdir -p /app/data/files && useradd --system --uid 10001 app && chown -R app /app
USER app
COPY --from=build /app.jar /app/app.jar
ENV SERVER_PORT=8080 FILE_STORAGE_DIR=/app/data/files
EXPOSE 8080
# Small memory, to fit a 512 MB free server.
# TieredStopAtLevel=1: much faster start on the free plan's small CPU share.
# Memory (2026-12-28): the heap, class data and compiled code must all fit in the free plan's 512 MB, or the
# server is killed and restarts again and again. Measured: about 450 MB with a 200 MB heap (was over 500).
ENTRYPOINT ["java", "-Xmx200m", "-Xms64m", "-XX:MaxMetaspaceSize=170m", "-XX:ReservedCodeCacheSize=40m", \
            "-XX:MaxDirectMemorySize=32m", "-XX:+UseSerialGC", "-Xss512k", "-XX:TieredStopAtLevel=1", \
            "-XX:+ExitOnOutOfMemoryError", "-Dspring.jmx.enabled=false", "-jar", "/app/app.jar"]
