FROM eclipse-temurin:25-jdk AS build

WORKDIR /app

COPY gradlew gradlew.bat settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY config ./config
COPY backend/build.gradle.kts backend/build.gradle.kts
COPY backend/src backend/src

# settings.gradle.kts includes :vendor-mock; its directory must exist for
# project configuration even though this image only builds :backend.
RUN mkdir -p vendor-mock

RUN --mount=type=cache,target=/root/.gradle,id=gradle-cache,sharing=locked ./gradlew :backend:bootJar -x test --no-daemon

FROM eclipse-temurin:25-jre

RUN apt-get update \
  && apt-get install -y --no-install-recommends curl \
  && rm -rf /var/lib/apt/lists/* \
  && groupadd -r appuser \
  && useradd -r -g appuser appuser

WORKDIR /app

COPY --from=build /app/backend/build/libs/backend-0.0.1-SNAPSHOT.jar app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
