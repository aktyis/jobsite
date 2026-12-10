plugins { id("jobsite.locked-tests") }

dependencies {
  // Upstream contracts.api stubbed with @TestConfiguration beans (Foundations §10.5) and upstream
  // events delivered through the kernel transport: BC-01, BC-02, BC-03 (built), BC-09 (frozen).
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":document-language-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
}
