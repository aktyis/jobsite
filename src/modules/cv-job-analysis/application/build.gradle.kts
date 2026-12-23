plugins { id("jobsite.application") }

dependencies {
  // Consumed events: BC-04 #3/#4/#5/#8/#48, BC-07 #22/#23, BC-02 #36, BC-14 #39 (frozen contracts.events).
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":back-office-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
