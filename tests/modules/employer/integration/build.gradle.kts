plugins { id("jobsite.locked-tests") }

// BC-05 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the employer module wired as
// the host wires it, upstream BC-01/BC-02/BC-03 replaced by fakes of their frozen contracts.api
// (plan rule 12, Q-BC05-P11), plus adapter contract tests without a database.
dependencies {
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":document-language-contracts"))
}
