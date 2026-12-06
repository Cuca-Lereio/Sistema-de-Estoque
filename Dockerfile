FROM node:24-bookworm-slim AS interface
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci --ignore-scripts --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.10.0-eclipse-temurin-27 AS compilacao
WORKDIR /app
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=interface /app/dist ./src/main/resources/static
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:25-jre@sha256:9d77fb5aea608a432ba5d27f56955e785b8f7f2f646672f702d1c662d4de556c AS runtime
# O processo Java é o PID 1. A distribuição inclui um supervisor sem uso.
RUN rm /usr/bin/pebble
# Não inclui as camadas da imagem base que ainda continham o supervisor.
FROM scratch
COPY --from=runtime / /
ENV JAVA_HOME=/opt/java/openjdk \
    PATH=/opt/java/openjdk/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    LANG=en_US.UTF-8 LANGUAGE=en_US:en LC_ALL=en_US.UTF-8
WORKDIR /app
COPY --from=compilacao /app/target/sistema-de-estoque-0.7.1.jar /app/sistema.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/sistema.jar"]
