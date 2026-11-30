// Common Java setup for every JobSite project: toolchain 21, Error Prone, Spotless, JUnit 5, JaCoCo.
import net.ltgt.gradle.errorprone.errorprone

plugins {
  `java-library`
  jacoco
  id("com.diffplug.spotless")
  id("net.ltgt.errorprone")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(ver("java").toInt()) } }

jacoco { toolVersion = ver("jacoco") }

dependencies {
  "implementation"(platform(lib("spring-boot-bom")))
  "testImplementation"(platform(lib("spring-boot-bom")))
  "testImplementation"(platform(lib("junit-bom")))
  "testImplementation"(lib("junit-jupiter"))
  "testImplementation"(lib("assertj"))
  "testRuntimeOnly"(lib("junit-platform-launcher"))
  "errorprone"(lib("errorprone-core"))
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.release = ver("java").toInt()
  options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial"))
  options.errorprone.disableWarningsInGeneratedCode = true
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
  testLogging { events("failed", "skipped") ; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

spotless {
  java {
    target("src/*/java/**/*.java")
    googleJavaFormat(ver("google-java-format"))
    removeUnusedImports()
    trimTrailingWhitespace()
    endWithNewline()
  }
}
