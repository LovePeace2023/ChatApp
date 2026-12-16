# A Dockerfile is a recipe for an IMAGE: the app plus everything it needs to run.
# A running copy of an image is called a CONTAINER.

# ---------- Stage 1: build the app (needs the full JDK) ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Copy the build files first and download the libraries.
# Docker remembers this step, so the next build is fast unless these files change.
COPY gradlew settings.gradle build.gradle gradle.properties ./
COPY gradle gradle
RUN ./gradlew dependencies --configuration runtimeClasspath --no-daemon --quiet > /dev/null

COPY src src
RUN ./gradlew bootJar --no-daemon --quiet

# ---------- Stage 2: the final image (only a JRE and the app, so it's smaller) ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Run as a normal user, not root. If someone breaks into the app, they can do less damage.
RUN useradd --system --no-create-home chatapp
USER chatapp

COPY --from=build /app/build/libs/ChatApp-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

# Java may use up to half of the container's memory for its objects (the "heap").
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
