plugins { id("jobsite.application") }

dependencies {
  // Consumed events (frozen contracts.events). Only application.subscriber uses them (R1, R10).
  implementation(project(":identity-access-contracts"))
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
  implementation(project(":matching-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":job-discovery-contracts"))
  implementation(project(":application-tracking-contracts"))
  testImplementation(project(":building-blocks-testing"))
  testImplementation("org.mockito:mockito-core")
}
