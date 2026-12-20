# ---- Build stage: compile and package the Spring Boot jar ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- Runtime stage: slim JRE, non-root user ----
FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S loanflow && adduser -S loanflow -G loanflow
WORKDIR /app
COPY --from=build /workspace/target/loanflow.jar app.jar
RUN mkdir -p /app/uploads && chown -R loanflow:loanflow /app
USER loanflow

ENV STORAGE_PATH=/app/uploads \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseG1GC"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD wget -qO- http://localhost:8080/actuator/health/readiness | grep -q UP || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
