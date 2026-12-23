plugins { id("jobsite.locked-tests") }

// BC-12 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-12's own domain ports and
// repositories (slice plan rule 17). Upstream events are the real frozen records (BC-02 #36, BC-04
// #7/#8/#9/#48, BC-05 #21a/#21c/#50, BC-07 #22-#28); the upstream readers are replaced by fakes of
// the BC-12 *ports*, so no BC-02/03/05/06/07/09/11 api type is used at this level.
dependencies {
  testImplementation(project(":job-discovery-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  // WARN / INFO capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
