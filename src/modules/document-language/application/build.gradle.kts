plugins { id("jobsite.application") }

dependencies {
  // #8 AccountDeletionRequested in, #46 SeekerDataPurged / PurgeContext out (package §8; R10: subscriber only).
  implementation(project(":job-seeker-profile-contracts"))
}
