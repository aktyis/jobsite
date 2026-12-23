plugins { id("jobsite.locked-tests") }

// BC-09 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-09's own domain ports and
// repositories. Upstream events are the real frozen records (BC-04 #3/#4/#5/#8/#48, BC-07 #22/#23,
// BC-02 #36, BC-14 #39); the upstream readers are replaced by fakes of the BC-09 *ports*
// (slice plan rule 12), so no BC-02/03/04/07 api type is used here.
dependencies {
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":back-office-contracts"))
  // WARN / INFO capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
