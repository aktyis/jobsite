plugins { id("jobsite.locked-tests") }

// BC-08 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-08's own domain ports and
// repositories. No BC-07 type is used here: the BC-07 compliance service is replaced by a fake of
// the BC-08 port JobSchemaCompliancePort (slice plan rule 12).
dependencies {
  // T-BC08-A17 WARN capture and the no-personal-data log checks (Q-BC03-PL-08):
  // System.Logger -> SLF4J -> Logback ListAppender.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
