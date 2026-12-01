FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace/server

COPY gradle/libs.versions.toml /workspace/gradle/
COPY config/detekt/detekt.yml /workspace/config/detekt/
COPY server/gradle/wrapper/ gradle/wrapper/
COPY server/gradlew server/settings.gradle.kts server/build.gradle.kts server/gradle.properties ./
COPY server/src/main/ src/main/
RUN sed -i 's/\r$//' gradlew && sh gradlew --no-daemon installDist

FROM eclipse-temurin:17-jre
WORKDIR /opt/rustor
COPY --from=build /workspace/server/build/install/RusTorServer/ ./
ENV RUSTOR_BIND_HOST=0.0.0.0
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/opt/rustor/bin/RusTorServer"]
