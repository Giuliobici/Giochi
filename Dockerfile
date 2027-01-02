# Three stages: each toolchain builds its half, and only what came out of them
# reaches the image that runs — a JRE, the jar, the pages and the migrations.

# --- the pages: Vite, TypeScript, React's sources ---------------------------
FROM node:24-bookworm-slim AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-fund --no-audit
# the version the pages print and compare with the server's (../VERSION from here)
COPY VERSION /VERSION
COPY frontend ./
RUN npm run build

# --- the server: Gradle and the Kotlin compiler ------------------------------
FROM eclipse-temurin:21-jdk AS backend
WORKDIR /backend
# the wrapper and the build files first, so the dependencies are a cached layer
# that a change to the sources does not invalidate
COPY backend/gradlew backend/settings.gradle.kts backend/build.gradle.kts ./
COPY backend/gradle ./gradle
RUN ./gradlew --no-daemon --quiet dependencies > /dev/null
COPY backend/src/main ./src/main
# the version /api/version answers with (../VERSION from here)
COPY VERSION /VERSION
RUN ./gradlew --no-daemon --quiet buildFatJar

# --- what runs ---------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S game && adduser -S -G game game
COPY --from=backend /backend/build/libs/chibeve.jar ./chibeve.jar
COPY --from=frontend /frontend/dist ./frontend/dist
COPY db ./db
USER game

# A small machine (Render's free plan has 512 MB): the heap takes a share of
# what the container is given rather than a quarter of the host's memory, and
# the serial collector is the one that costs least for a handful of players.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080
CMD ["java", "-jar", "chibeve.jar"]
