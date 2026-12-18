FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

COPY app/gradlew app/gradlew.bat ./
COPY app/gradle ./gradle
COPY app/build.gradle app/settings.gradle ./
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY app/src ./src
RUN ./gradlew clean bootJar jacocoTestCoverageVerification --no-daemon

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=builder /workspace/build/libs/*.jar app.jar

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=20s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]