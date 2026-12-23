plugins { id("jobsite.application") }

dependencies {
  // Consumed events (frozen contracts.events): BC-05 #21a / #21b, BC-11 #18, BC-08 #34. Only
  // application.subscriber uses them.
  implementation(project(":employer-contracts"))
  implementation(project(":matching-contracts"))
  implementation(project(":partner-integration-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
