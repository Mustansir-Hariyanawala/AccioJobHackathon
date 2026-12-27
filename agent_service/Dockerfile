# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests need a live PostgreSQL, so run them before pushing, not in the image build.
RUN mvn -B -q clean package -DskipTests

# Run stage
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/backend-0.0.1-SNAPSHOT.jar app.jar
ENV TZ=Asia/Kolkata \
    SPRING_PROFILES_ACTIVE=prod
USER 10001
EXPOSE 8080
# Flags are here, not in JAVA_TOOL_OPTIONS, so a Render env var cannot overwrite them.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-Duser.timezone=Asia/Kolkata", "-jar", "app.jar"]
