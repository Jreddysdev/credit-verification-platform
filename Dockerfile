FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2/repository set -eu; for delay in 0 15 30; do sleep "$delay"; if mvn -B -U -Dmaven.wagon.http.retryHandler.count=3 package; then exit 0; fi; done; exit 1
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd -r app && useradd -r -g app app
COPY --from=build /app/target/credit-verification-0.1.0.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
