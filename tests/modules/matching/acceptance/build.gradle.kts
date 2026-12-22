plugins { id("jobsite.locked-tests") }

// BC-11 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-11's own domain ports and
// repositories. Upstream events are the real frozen records (BC-04 #6/#7/#8/#9/#47/#48, BC-07
// #22/#25-#28, BC-05 #21d/#51, BC-09 #12/#13, BC-10 #37, BC-13 #40/#42); the upstream readers are
// replaced by fakes of the BC-11 *ports* (slice plan rule 18), so no BC-02/05/09 api type is used.
dependencies {
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":activity-tracking-contracts"))
  testImplementation(project(":application-tracking-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
  // WARN / INFO capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
