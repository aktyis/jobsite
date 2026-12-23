plugins { id("jobsite.application") }

dependencies {
  // Consumed events (frozen contracts.events), used only in application.subscriber (R10):
  // BC-02 #36, BC-04 #7/#8/#9/#48, BC-05 #21a/#21c/#50, BC-07 #22-#28.
  implementation(project(":taxonomy-contracts"))
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":employer-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
