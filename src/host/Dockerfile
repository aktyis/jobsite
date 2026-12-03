# JobSite host image (Foundations §7.1). Build the jar first: ./gradlew :host:bootJar
# (docker compose build context = repository root; see .dockerignore).
FROM eclipse-temurin:21-jre
WORKDIR /app
# Tesseract OCR with Arabic + English data for TikaTesseractExtractionEngine (Q-BC03-PL-04, BC03-Q03).
# Tika's TesseractOCRParser runs the `tesseract` binary from PATH. If it is missing at startup the
# app uses jobsite.adapters.text-extraction=tika and OCR returns EXTRACTION_FAILED.
#
# Test runner (how tests get Tesseract):
#   - Only OCR tests (T-BC03-I06 and other image/scanned-PDF cases) need the binary. They must be guarded
#     with a JUnit assumption, e.g. assumeTrue(TesseractProbe.available("ara", "eng"),
#     "SKIPPED: tesseract with ara+eng not on PATH (Q-BC03-PL-04)"), where the probe runs
#     `tesseract --list-langs`. No other test may skip on this assumption.
#   - Local dev (macOS): brew install tesseract tesseract-lang   (Linux: apt-get install the 3 packages below).
#   - CI / authoritative run: run the Gradle test task in a JDK 21 container with the same 3 apt packages
#     (same Ubuntu base as this image), so OCR tests execute instead of skipping. A skipped OCR test is
#     reported as a gap, never as a pass.
RUN apt-get update \
 && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-ara tesseract-ocr-eng \
 && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 jobsite
COPY out/host/libs/jobsite-host.jar /app/jobsite-host.jar
USER jobsite
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/jobsite-host.jar"]
