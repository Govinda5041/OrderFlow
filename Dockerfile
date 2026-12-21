FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/orderflow.jar orderflow.jar
USER 10001:10001
ENTRYPOINT ["java", "-Xmx256m", "-XX:ActiveProcessorCount=2", "-jar", "/app/orderflow.jar"]
