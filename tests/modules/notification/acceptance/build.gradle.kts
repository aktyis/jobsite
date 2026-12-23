plugins { id("jobsite.locked-tests") }

// BC-15 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-15's own domain ports and
// repositories. Upstream events are the real frozen records of BC-01 (#43), BC-04 (#1, #2, #8, #9,
// #48, #53), BC-05 (#19, #21a, #21b, #21d, #49, #50, #51), BC-07 (#24, #26, #28), BC-09 (#10, #11),
// BC-11 (#14, #15, #16), BC-12 (#33) and BC-13 (#40, #41); the upstream readers (BC-01 / 05 / 07)
// are replaced by fakes of the BC-15 *ports* (slice plan rule 15), so no foreign contracts.api
// type is used here.
dependencies {
  testImplementation(project(":notification-contracts"))
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":job-discovery-contracts"))
  testImplementation(project(":application-tracking-contracts"))
  // WARN / INFO capture and the log privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
