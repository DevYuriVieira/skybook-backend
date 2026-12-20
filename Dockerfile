# syntax=docker/dockerfile:1

FROM maven:3.9-eclipse-temurin-21-alpine AS deps
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

# ------------------------------------------------------------------
# Dev stage: Maven spring-boot:run with bind mount + Compose Watch
# ------------------------------------------------------------------
FROM deps AS dev
COPY src ./src
EXPOSE 8080
CMD ["mvn", "spring-boot:run", "-Dspring-boot.run.jvmArguments=-XX:+UseZGC -XX:+ZGenerational"]

# ------------------------------------------------------------------
# Builder & Production stage (default): minimal non-root JRE 21 + ZGC
# ------------------------------------------------------------------
FROM deps AS builder
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS prod
WORKDIR /app
RUN addgroup -S skybook && adduser -S skybook -G skybook
USER skybook
COPY --from=builder /app/target/*.jar app.jar
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
  CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-XX:+UseZGC", "-XX:+ZGenerational", "-jar", "/app/app.jar"]
