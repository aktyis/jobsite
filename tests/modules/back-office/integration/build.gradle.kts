plugins { id("jobsite.locked-tests") }

// BC-14 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the back-office module
// wired as the host wires it (BackOfficeModuleConfiguration + BackOfficeApiConfiguration). The ten
// owner modules are replaced by fakes of their frozen contracts.api (slice plan rule 16), so the
// real BC-14 adapters run; upstream events enter through the kernel transport. Plus the module
// ArchUnit checks.
dependencies {
  testImplementation(project(":back-office-contracts"))
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  testImplementation(project(":activity-tracking-contracts"))
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
