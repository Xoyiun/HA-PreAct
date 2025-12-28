FROM maven:3.9.4-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/target/ha_java_agent-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar","run"]
