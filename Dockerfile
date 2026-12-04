# syntax=docker/dockerfile:1

# Verdix production image: the React app and the Spring Boot API in one container.
# Build from the repo root (the context needs both frontend/ and backend/):
#   docker build -t verdix .
#
# Three stages. Only the last one ships; Node, Gradle, the JDK and all source code stay behind.
# In each build stage the dependency manifests are copied before the source, so Docker's layer cache
# skips the slow download step whenever only code changed.

################################################################################
# 1. Frontend: compile the React app into static files (frontend/dist).
FROM node:22-alpine AS frontend
WORKDIR /app

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
# VITE_API_BASE_URL is left empty on purpose: the API is served from the same origin, so the app
# calls relative /api/... URLs and needs no CORS.
RUN npm run build

################################################################################
# 2. Backend: build the Spring Boot jar, with the React build inside it as static resources.
FROM eclipse-temurin:21-jdk-jammy AS backend
WORKDIR /app

COPY --chmod=0755 backend/gradlew ./
COPY backend/gradle/ gradle/
COPY backend/build.gradle backend/settings.gradle ./
# Downloads Gradle itself and every dependency. The cache mount keeps them between builds on the
# same machine without baking them into a layer.
RUN --mount=type=cache,target=/root/.gradle ./gradlew dependencies --no-daemon > /dev/null

COPY backend/src/ src/
COPY --from=frontend /app/dist/ src/main/resources/static/
# Tests are not run here: CI (GitHub Actions) runs them before Render is allowed to deploy.
RUN --mount=type=cache,target=/root/.gradle ./gradlew bootJar --no-daemon

################################################################################
# 3. Runtime: a JRE (no compiler) and the jar.
FROM eclipse-temurin:21-jre-jammy AS final

# Never run as root: a compromised app then can't modify the image or install anything.
ARG UID=10001
RUN adduser --disabled-password --gecos "" --home /nonexistent --shell /sbin/nologin \
        --no-create-home --uid "${UID}" appuser

WORKDIR /app
COPY --from=backend /app/build/libs/app.jar app.jar
COPY --chmod=0755 docker-entrypoint.sh ./
# AvatarStorage writes profile pictures to ./uploads; the non-root user must own it.
RUN mkdir uploads && chown appuser uploads
USER appuser

# Size the heap from the container's memory limit (not the host's) and, if it ever runs out, exit
# so the platform restarts a fresh JVM instead of limping along.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

ENTRYPOINT ["./docker-entrypoint.sh"]
