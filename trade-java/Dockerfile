FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace/trade-java
COPY trade-java/pom.xml .
COPY trade-java/maven-settings.xml .
COPY trade-java/src ./src
COPY scripts/migrations /workspace/scripts/migrations
RUN --mount=type=cache,id=aegisgate-maven,target=/root/.m2,sharing=locked \
    mvn -s maven-settings.xml -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* && useradd --system --uid 10001 aegisgate
WORKDIR /app
COPY --from=build /workspace/trade-java/target/trade-0.1.0.jar app.jar
USER 10001
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app/app.jar"]
