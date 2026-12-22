plugins { id("jobsite.application") }

dependencies {
  // Consumed events: BC-05 #21d, BC-02 #36, BC-08 #35 (frozen contracts.events).
  implementation(project(":employer-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":partner-integration-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
