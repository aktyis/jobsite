plugins { id("jobsite.locked-tests") }

// BC-05 acceptance tests (Foundations §10.3): InMemoryBus + fakes of BC-05's own domain ports.
dependencies {
  // #45 UserAccountActivated / AccountType are delivered to employer.UserAccountActivatedHandler.
  testImplementation(project(":identity-access-contracts"))
  // T-BC05-A31 WARN capture (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback ListAppender.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
