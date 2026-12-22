plugins { id("jobsite.locked-tests") }

// BC-08 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the partner-integration
// module wired as the host wires it. BC-07 is not built (wave 3): its frozen contract
// JobPostingSchemaCompliance is replaced by a test bean (slice plan rule 12, XR-46); BC-06
// ContentQueries by a fake. Plus adapter contract tests without a database and the module's
// ArchUnit checks T-BC08-I08 / I09.
dependencies {
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":content-contracts"))
  testImplementation(libs.archunit)
}
