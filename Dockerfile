FROM node:24-bookworm-slim AS interface
WORKDIR /app
COPY frontend/package*.json ./
RUN npm install --ignore-scripts --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-25 AS compilacao
WORKDIR /app
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=interface /app/dist ./src/main/resources/static
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=compilacao /app/target/sistema-de-estoque-0.6.0.jar /app/sistema.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/sistema.jar"]
