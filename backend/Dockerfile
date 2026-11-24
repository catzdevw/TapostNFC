# Build context: repository root. No production credentials copied to image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY backend/pom.xml /workspace/pom.xml
RUN mvn -B -q -DskipTests dependency:go-offline
COPY backend/src /workspace/src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN groupadd -r tapost && useradd -r -g tapost -u 10001 tapost
COPY --from=build --chown=tapost:tapost /workspace/target/tapost-backend-0.2.0-SNAPSHOT.jar /app/tapost.jar
USER tapost
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70.0","-jar","/app/tapost.jar"]
