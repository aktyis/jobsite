plugins { id("jobsite.locked-tests") }

// BC-07 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-07's own domain ports and
// repositories. Upstream events are the real frozen records: BC-05 #21d / #51, BC-02 #36, BC-08 #35.
dependencies {
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  // Worker WARN capture and log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
