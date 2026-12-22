plugins { id("jobsite.locked-tests") }

// BC-10 integration tests (Foundations §10.5): Testcontainers PostgreSQL, the activity-tracking
// module wired as the host wires it. BC-10 makes no synchronous call, so there are no upstream
// fakes; upstream events are real contract records handed to the kernel transport as if relayed
// from the publisher's outbox. Plus the module's ArchUnit checks (T-BC10-I08).
dependencies {
  testImplementation(project(":identity-access-contracts"))
  testImplementation(project(":job-seeker-profile-contracts"))
  testImplementation(project(":employer-contracts"))
  testImplementation(project(":job-posting-contracts"))
  testImplementation(project(":partner-integration-contracts"))
  testImplementation(project(":matching-contracts"))
  testImplementation(project(":job-discovery-contracts"))
  testImplementation(project(":application-tracking-contracts"))
  testImplementation(libs.archunit)
}
