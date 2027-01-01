FROM node:24-bookworm-slim AS frontend
WORKDIR /build
COPY frontend/package*.json ./
RUN npm ci --no-fund --no-audit
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml ./
COPY backend/src/main/ src/main/
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S game && adduser -S -G game game
COPY --from=backend /build/target/dependency/ lib/
COPY --from=backend /build/target/app.jar ./
COPY --from=frontend /build/dist/ web/public/
USER game
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-cp", "app.jar:lib/*:web", "it.chibeve.ApplicationKt"]
