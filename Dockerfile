FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/weather-app-0.0.1-SNAPSHOT.jar /app/weather-app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/weather-app.jar"]
