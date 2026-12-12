# Stage 1: Build Spring Boot executable JAR
FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn package -DskipTests -B

# Stage 2: Minimal runtime image with Docker CLI (to invoke host Docker daemon via socket)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache docker-cli curl

COPY --from=build /app/target/*.jar app.jar

EXPOSE 3001

HEALTHCHECK --interval=15s --timeout=5s --start-period=20s --retries=3 \
  CMD curl -fsS http://localhost:3001/api/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
