// :tests-kernel — locked shared-kernel tests (Foundations §10.1).
//   src/test/java            -> :tests-kernel:test            (no database; runs in gate.sh unit)
//   src/integrationTest/java -> :tests-kernel:integrationTest (JDBC buses, outbox/inbox, K-47; Testcontainers;
//                               runs in gate.sh integration)
plugins { id("jobsite.locked-tests") }

val integrationTest by sourceSets.creating {
  compileClasspath += sourceSets.test.get().output
  runtimeClasspath += sourceSets.test.get().output
}

configurations["integrationTestImplementation"].extendsFrom(configurations.testImplementation.get())
configurations["integrationTestRuntimeOnly"].extendsFrom(configurations.testRuntimeOnly.get())

dependencies { "integrationTestImplementation"(libs.spring.security.test) }

val integrationTestTask = tasks.register<Test>("integrationTest") {
  group = "verification"
  description = "Kernel tests that need PostgreSQL (Testcontainers)"
  testClassesDirs = integrationTest.output.classesDirs
  classpath = integrationTest.runtimeClasspath
  shouldRunAfter(tasks.test)
}
