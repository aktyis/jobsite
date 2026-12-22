plugins { id("jobsite.locked-tests") }

// BC-10 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-10's own domain
// repositories. BC-10 consumes events only and calls no module synchronously, so every upstream
// input is an EventEnvelope of the real frozen contract record of BC-01, 04, 05, 07, 08, 11, 12,
// 13 (slice plan rule 13: no stub bean). BC-11/12/13 are not built yet; only their contracts are.
dependencies {
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":job-discovery-contracts"))
  testImplementation(project(":application-tracking-contracts"))
  // Log-privacy checks (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback ListAppender.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
