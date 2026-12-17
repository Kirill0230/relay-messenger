# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY common/build.gradle.kts common/
COPY contracts/build.gradle.kts contracts/
COPY user-service/build.gradle.kts user-service/
COPY chat-service/build.gradle.kts chat-service/
COPY audit-service/build.gradle.kts audit-service/
COPY integration-tests/build.gradle.kts integration-tests/
COPY contracts/src contracts/src
COPY common/src common/src
COPY user-service/src user-service/src
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew :user-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S relay && adduser -S -G relay -u 10001 relay
WORKDIR /app
COPY --from=build --chown=relay:relay /workspace/user-service/build/libs/user-service.jar app.jar
USER relay
EXPOSE 8081 9091
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
