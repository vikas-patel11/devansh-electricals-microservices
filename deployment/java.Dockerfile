# Builds every Spring Boot module once; the SERVICE build argument picks the jar to run.
# Build context: repository root.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -f devansh-electricals-parent/pom.xml clean package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && useradd --system app
ARG SERVICE
COPY --from=build /src/*/target/devansh-${SERVICE}-0.0.1-SNAPSHOT.jar /app/app.jar
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
