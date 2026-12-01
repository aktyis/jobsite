// :tests-kernel — locked shared-kernel tests (Foundations §10.1).
//   src/test/java            -> :tests-kernel:test            (no database; runs in gate.sh unit)
//   src/integrationTest/java -> :tests-kernel:integrationTest (JDBC buses, outbox/inbox, K-47, R24;
//                               Testcontainers; runs in gate.sh integration)
plugins { id("jobsite.locked-tests") }

// Independent of src/test (no shared fixtures), so both source sets compile, and report, on their
// own: gate.sh red KERNEL shows the missing kernel symbols of both (test-auditor S1).
val integrationTest by sourceSets.creating

// Report every missing symbol, not only javac's first 100 (red-for-the-right-reason evidence).
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.addAll(listOf("-Xmaxerrs", "10000")) }

configurations["integrationTestImplementation"].extendsFrom(configurations.testImplementation.get())
configurations["integrationTestRuntimeOnly"].extendsFrom(configurations.testRuntimeOnly.get())

dependencies {
  "integrationTestImplementation"(libs.spring.security.test)
  // R24 (questions.md §J P1-ARCH-Q6): runs every enabled module's Flyway migrations exactly as
  // Foundations §7.4 item 1 configures them, then inspects pg_constraint.
  "integrationTestImplementation"(libs.flyway.core)
  "integrationTestRuntimeOnly"(libs.flyway.postgresql)
  // K-72: Bean Validation on the fixture controller's request DTO (Foundations §9.1).
  "integrationTestImplementation"(libs.spring.boot.starter.validation)
}

val integrationTestTask = tasks.register<Test>("integrationTest") {
  group = "verification"
  description = "Kernel tests that need PostgreSQL (Testcontainers)"
  testClassesDirs = integrationTest.output.classesDirs
  classpath = integrationTest.runtimeClasspath
  shouldRunAfter(tasks.test)
  // R24 discovers enabled modules (src/modules/<m>/domain/build.gradle.kts, as settings.gradle.kts)
  // and their migration folders below the repository root.
  systemProperty("jobsite.rootDir", rootDir.absolutePath)
  inputs.files(
      fileTree(rootDir.resolve("src")) {
        include("**/*.sql")
        include("modules/*/domain/build.gradle.kts")
        exclude("**/out/**")
      }
    )
    .withPropertyName("migrationsAndModules")
    .withPathSensitivity(PathSensitivity.RELATIVE)
}
