plugins { id("jobsite.application") }

dependencies {
  // Consumed events (frozen contracts.events): BC-04 #6/#7/#8/#9/#47/#48, BC-07 #22/#25-#28,
  // BC-05 #21d/#51, BC-09 #12/#13, BC-10 #37, BC-13 #40/#42.
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":activity-tracking-contracts"))
  implementation(project(":application-tracking-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
