// :host — the Spring Boot application and only composition root (Foundations §1.2, R11).
import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
  id("jobsite.java-base")
  id("org.springframework.boot")
}

dependencies {
  "implementation"(lib("spring-boot-starter-actuator"))
  "implementation"(lib("spring-boot-starter-web"))
  "implementation"(lib("springdoc-openapi"))
  "runtimeOnly"(lib("postgresql"))
  "testImplementation"(lib("spring-boot-starter-test"))
}

// Only the executable jar is needed (src/host/Dockerfile copies it).
tasks.named<Jar>("jar") { enabled = false }

tasks.named<BootJar>("bootJar") { archiveFileName = "jobsite-host.jar" }

// ./gradlew :host:bootRun uses the 'local' profile unless one is given (Foundations §7.2).
tasks.named<BootRun>("bootRun") {
  if (System.getProperty("spring.profiles.active") == null && System.getenv("SPRING_PROFILES_ACTIVE") == null) {
    systemProperty("spring.profiles.active", "local")
  }
}
