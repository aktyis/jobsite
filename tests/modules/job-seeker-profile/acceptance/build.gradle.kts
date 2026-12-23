plugins { id("jobsite.locked-tests") }

dependencies {
  // Upstream event contracts used to drive the BC-04 subscribers (slice plan rule 2): #45 (BC-01),
  // #36 (BC-02), #10/#11 (BC-09, not built yet: frozen contracts only).
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":taxonomy-contracts"))
  testImplementation(project(":cv-job-analysis-contracts"))
  // Reconciler WARN/ERROR capture (plan S8, Q-BC03-PL-08): System.Logger -> SLF4J -> Logback.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
