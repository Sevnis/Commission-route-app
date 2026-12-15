FROM eclipse-temurin:25-jdk AS build

WORKDIR /app

COPY gradlew gradlew.bat settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY config ./config
COPY vendor-mock/build.gradle.kts vendor-mock/build.gradle.kts
COPY vendor-mock/src vendor-mock/src

# settings.gradle.kts includes :backend; its directory must exist for
# project configuration even though this image only builds :vendor-mock.
RUN mkdir -p backend

RUN --mount=type=cache,target=/root/.gradle,id=gradle-cache,sharing=locked ./gradlew :vendor-mock:jar :vendor-mock:stageExtensionDeps -x test --no-daemon

# Official WireMock image. Its entrypoint runs wiremock.Run with
# /var/wiremock/lib/*:/var/wiremock/extensions/* on the classpath, so our
# transformer registers via META-INF/services (no --extensions flag).
# `latest` tracks current WireMock 3.x on JRE 17 (extension compiled
# release 17); pinned by digest to the version pulled 2026-12-13.
FROM wiremock/wiremock@sha256:0d4ecb3e4dc8213fd7a4d37d6a78f6e6b553a6d2e15bd51b0999781282ac61b3

# curl for the compose healthcheck (__admin/health).
RUN apt-get update \
  && apt-get install -y --no-install-recommends curl \
  && rm -rf /var/lib/apt/lists/*

# slf4j-api + Jackson for the transformer. The image's WireMock uses
# relocated slf4j (wiremock/org/slf4j), so org.slf4j.LoggerFactory must
# come from a real slf4j-api jar (the wiremock-standalone fat jar only
# contains the relocated copy). Jars land in /var/wiremock/lib/ so the
# entrypoint classpath (-cp /var/wiremock/lib/*:/var/wiremock/extensions/*)
# can find them.
RUN mkdir -p /var/wiremock/lib \
  && curl -fsSL -o /var/wiremock/lib/slf4j-api.jar https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar \
  && curl -fsSL -o /var/wiremock/lib/jackson-databind.jar https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.20.1/jackson-databind-2.20.1.jar \
  && curl -fsSL -o /var/wiremock/lib/jackson-core.jar https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.20.1/jackson-core-2.20.1.jar \
  && curl -fsSL -o /var/wiremock/lib/jackson-annotations.jar https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.20/jackson-annotations-2.20.jar \
  && chown -R 1000:1000 /var/wiremock/lib

COPY --from=build /app/vendor-mock/build/extensions/ /var/wiremock/extensions/
COPY --from=build /app/vendor-mock/build/libs/vendor-mock-0.0.1-SNAPSHOT.jar /var/wiremock/extensions/commission-extension.jar
COPY vendor-mock/mappings /home/wiremock/mappings/
