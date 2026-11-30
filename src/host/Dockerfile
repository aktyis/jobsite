# JobSite host image (Foundations §7.1). Build the jar first: ./gradlew :host:bootJar
# (docker compose build context = repository root; see .dockerignore).
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 jobsite
COPY out/host/libs/jobsite-host.jar /app/jobsite-host.jar
USER jobsite
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/jobsite-host.jar"]
