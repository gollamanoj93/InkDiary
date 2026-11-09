# Inkfold API image for Azure App Service (Linux, container).
# Build:  docker build -t inkfold-api backend/        (or: az acr build -r <registry> -t inkfold-api:<tag> backend/)
# Run:    docker run -p 8080:8080 -e SPRING_PROFILES_ACTIVE=prod -e INKDAY_DB_URL=... inkfold-api

# --- 1. Build the jar with Java 25 and the Maven wrapper ---
FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src/ src/
# The tests run in CI before the image is built; skip them here.
RUN ./mvnw -q -B -DskipTests package && cp target/inkday-api-*.jar /app.jar

# --- 2. Small runtime image: JRE only, no build tools, runs as a non-root user ---
FROM eclipse-temurin:25-jre-noble
RUN groupadd --system --gid 10001 inkfold && useradd --system --uid 10001 --gid inkfold --no-create-home inkfold
WORKDIR /app

# Azure Monitor (Application Insights) Java agent: request, dependency, error and log telemetry.
# Pinned version with the checksum Maven Central publishes; only switched on when
# APPLICATIONINSIGHTS_CONNECTION_STRING is set.
ADD --checksum=sha256:93a70c8f5d364c7e777f6c4d1b235dba91aef8448bd3fa94359f1d7f3e2eb0ec \
    https://repo1.maven.org/maven2/com/microsoft/azure/applicationinsights-agent/3.7.10/applicationinsights-agent-3.7.10.jar \
    /app/applicationinsights-agent.jar
COPY --from=build /app.jar /app/app.jar
RUN chmod 444 /app/app.jar /app/applicationinsights-agent.jar

USER inkfold
EXPOSE 8080
# Keep the heap inside the container's memory (App Service B1 has 1.75 GB).
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/urandom"
ENTRYPOINT ["sh", "-c", "if [ -n \"$APPLICATIONINSIGHTS_CONNECTION_STRING\" ]; then AGENT=-javaagent:/app/applicationinsights-agent.jar; fi; exec java $JAVA_OPTS $AGENT -jar /app/app.jar"]
