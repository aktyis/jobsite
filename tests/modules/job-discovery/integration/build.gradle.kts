plugins { id("jobsite.locked-tests") }

// BC-12 integration tests (Foundations §10.5): Testcontainers PostgreSQL and OpenSearch, the
// job-discovery module wired as the host wires it (JobDiscoveryModuleConfiguration +
// JobDiscoveryApiConfiguration). BC-02 / 03 / 05 / 06 / 07 / 09 / 11 are replaced by fakes of their
// frozen contracts.api, so the real BC-12 adapters run. Plus the module ArchUnit checks (T-BC12-I10).
// OpenSearchTestContainer comes with building-blocks-testing (api dependency).
dependencies {
  testImplementation(project(":job-discovery-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":document-language-contracts"))
  testImplementation(project(":content-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
  testImplementation(libs.archunit)
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
