# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml maven-settings.xml ./
RUN mvn -s maven-settings.xml -B -q dependency:go-offline

COPY src ./src
RUN mvn -s maven-settings.xml -B -DskipTests package

# Runtime stage (Debian-based JRE for reliable tzdata / Asia/Kolkata support)
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd -r spring && useradd -r -g spring spring
COPY --from=build /app/target/*.jar /app/app.jar
RUN chown spring:spring /app/app.jar

USER spring

ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=Asia/Kolkata \
    JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata -XX:MaxRAMPercentage=75.0"

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
