plugins { id("jobsite.application") }

// Other modules' contracts (slice plan rule 3): only application.subscriber imports their events.
dependencies {
  implementation(project(":identity-access-contracts"))
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":partner-integration-contracts"))
  implementation(project(":matching-contracts"))
  implementation(project(":job-discovery-contracts"))
  implementation(project(":application-tracking-contracts"))
}
