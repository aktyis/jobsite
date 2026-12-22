plugins { id("jobsite.locked-tests") }

// BC-11 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the matching module wired
// as the host wires it (MatchingModuleConfiguration + MatchingApiConfiguration). BC-02 / BC-05 /
// BC-09 are replaced by fakes of their frozen contracts.api (slice plan rule 18), so the real BC-11
// adapters run; upstream events enter through the kernel transport. Plus the module ArchUnit checks
// (T-BC11-A50).
dependencies {
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":activity-tracking-contracts"))
  testImplementation(project(":application-tracking-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
