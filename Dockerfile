FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre AS java-runtime

FROM debian:trixie-slim
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates chromium chromium-driver fonts-liberation \
    && rm -rf /var/lib/apt/lists/*
COPY --from=java-runtime /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk \
    PATH=/opt/java/openjdk/bin:$PATH \
    WEATHER_BROWSER_BINARY=/usr/bin/chromium \
    WEATHER_BROWSER_DRIVER=/usr/bin/chromedriver \
    WEATHER_BROWSER_NOSANDBOX=true
WORKDIR /app
COPY --from=build /build/target/weather-app-0.0.1-SNAPSHOT.jar /app/weather-app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/weather-app.jar"]
