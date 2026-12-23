plugins { id("jobsite.application") }

dependencies {
  // Consumed events (frozen contracts.events): BC-04 #8/#9/#48, BC-07 #26/#28. Only application.subscriber uses them.
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
