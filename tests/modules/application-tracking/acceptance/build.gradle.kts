plugins { id("jobsite.locked-tests") }

// BC-13 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-13's own domain ports and
// repositories. Upstream events are the real frozen records (BC-04 #8/#9/#48, BC-07 #26/#28); the
// upstream readers (BC-03/04/05/07) are replaced by fakes of the BC-13 *ports* (slice plan rule
// 16), so no foreign contracts.api type is used here.
dependencies {
  testImplementation(project(":application-tracking-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  // WARN / INFO capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
