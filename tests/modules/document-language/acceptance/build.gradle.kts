plugins { id("jobsite.locked-tests") }

dependencies {
  // AccountDeletionRequested (#8) in, SeekerDataPurged (#46) / PurgeContext out (BC-03 §8, R10).
  testImplementation(project(":job-seeker-profile-contracts"))
  // T-BC03-A14 log capture (Q-BC03-PL-08): System.Logger -> SLF4J -> Logback ListAppender.
  testRuntimeOnly(libs.slf4j.jdk.platform.logging)
}
