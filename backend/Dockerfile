# syntax=docker/dockerfile:1

# ---- Build the application jar ------------------------------------------------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test

# ---- Install the pinned ESLint used for JavaScript and TypeScript ------------
FROM node:22-bookworm-slim AS eslint
WORKDIR /eslint
COPY tools/eslint/package.json tools/eslint/package-lock.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY tools/eslint/eslint.config.mjs ./

# ---- Runtime ------------------------------------------------------------------
FROM eclipse-temurin:21-jre
ARG SEMGREP_VERSION=1.187.0

RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 python3-venv curl \
    && python3 -m venv /opt/semgrep \
    && /opt/semgrep/bin/pip install --no-cache-dir "semgrep==${SEMGREP_VERSION}" \
    && ln -s /opt/semgrep/bin/semgrep /usr/local/bin/semgrep \
    && apt-get clean && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home --uid 10001 codelens

# Node.js is only needed to run ESLint.
COPY --from=eslint /usr/local/bin/node /usr/local/bin/node
COPY --from=eslint /eslint /app/tools/eslint
COPY --from=build /workspace/build/libs/*.jar /app/codelens.jar

ENV ESLINT_DIRECTORY=/app/tools/eslint \
    SEMGREP_SEND_METRICS=off \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

WORKDIR /app
USER codelens
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/codelens.jar"]
