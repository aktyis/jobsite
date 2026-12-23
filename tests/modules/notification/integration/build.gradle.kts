plugins { id("jobsite.locked-tests") }

// BC-15 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the notification module
// wired as the host wires it (NotificationModuleConfiguration + NotificationApiConfiguration).
// BC-01 / BC-05 / BC-07 are replaced by fakes of their frozen contracts.api (slice plan rule 15), so
// the real BC-15 adapters run; upstream events enter through the kernel transport. Plus the module
// ArchUnit checks.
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
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
