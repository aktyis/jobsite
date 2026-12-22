plugins { id("jobsite.locked-tests") }

// BC-09 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the cv-job-analysis module
// wired as the host wires it. BC-02 / BC-03 / BC-04 / BC-07 are replaced by fakes of their frozen
// contracts.api (slice plan rule 12); BC-14 #39 and BC-04 events enter through the kernel transport.
// Plus the module ArchUnit checks (T-BC09-A37) and the facade tests that need the infrastructure
// adapters (T-BC09-A28 mapping, A33 time slice).
dependencies {
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":document-language-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":back-office-contracts"))
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
