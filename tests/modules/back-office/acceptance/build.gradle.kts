plugins { id("jobsite.locked-tests") }

// BC-14 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-14's own domain ports and
// repositories. Upstream events are the real frozen records (BC-05 #21a / #21b, BC-11 #18, BC-08
// #34); the ten owner modules are replaced by fakes of the BC-14 *ports* (slice plan rule 16), so
// no foreign contracts.api type is used here.
dependencies {
  testImplementation(project(":back-office-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  // WARN / INFO / ERROR capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J ->
  // Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
