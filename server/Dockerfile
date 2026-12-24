# Builds and runs the Centrix API. Render has no native Java runtime, so it deploys this image.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/centrix-api-*.jar app.jar
# Half of the container's memory for the heap leaves room for the rest of the JVM on a 512 MB instance.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC"
# Never fall back to the local profile, which has less secure defaults.
ENV SPRING_PROFILES_ACTIVE=production
EXPOSE 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
