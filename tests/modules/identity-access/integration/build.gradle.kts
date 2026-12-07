plugins { id("jobsite.locked-tests") }

dependencies {
  "testImplementation"(project(":job-seeker-profile-contracts"))
  "testImplementation"(project(":back-office-contracts"))
}

// T-BC01-I11 (Keycloak adapter contract) needs a Keycloak container: tag "keycloak", excluded from
// the default run (gate.sh integration / red), run on demand with
// ./gradlew :tests-identity-access-integration:keycloakTest (Q-BC01-P07).
tasks.named<Test>("test") { useJUnitPlatform { excludeTags("keycloak") } }

val testSourceSet = the<SourceSetContainer>()["test"]

tasks.register<Test>("keycloakTest") {
  description = "Runs the Keycloak adapter contract test (T-BC01-I11, Testcontainers Keycloak)."
  group = "verification"
  testClassesDirs = testSourceSet.output.classesDirs
  classpath = testSourceSet.runtimeClasspath
  useJUnitPlatform { includeTags("keycloak") }
}
