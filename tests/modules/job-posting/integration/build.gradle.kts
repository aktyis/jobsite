plugins { id("jobsite.locked-tests") }

// BC-07 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the job-posting module
// wired as the host wires it, upstream BC-05 / BC-02 replaced by fakes of their frozen
// contracts.api (plan rule 13), BC-08 #35 / BC-05 #21d / BC-02 #36 delivered through the kernel
// transport; adapter contract tests without a database; the I11 ArchUnit contracts check.
dependencies {
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  testImplementation(libs.archunit)
}
