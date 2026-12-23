plugins { id("jobsite.locked-tests") }

// BC-13 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the application-tracking
// module wired as the host wires it (ApplicationTrackingModuleConfiguration +
// ApplicationTrackingApiConfiguration). BC-03 / BC-04 / BC-05 / BC-07 are replaced by fakes of
// their frozen contracts.api (slice plan rule 16), so the real BC-13 adapters run; upstream events
// enter through the kernel transport. Plus the module ArchUnit checks.
dependencies {
  testImplementation(project(":application-tracking-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":document-language-contracts"))
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
