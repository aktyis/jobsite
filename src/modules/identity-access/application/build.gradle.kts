plugins { id("jobsite.application") }

dependencies {
  // #8 AccountDeletionRequested in, #46 SeekerDataPurged / PurgeContext out (package §8; R10:
  // application.subscriber / application.process only).
  implementation(project(":job-seeker-profile-contracts"))
  // #39 SystemSettingChanged in (package §8.2; R10: application.subscriber only).
  implementation(project(":back-office-contracts"))
}
