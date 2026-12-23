plugins { id("jobsite.locked-tests") }

// Upstream event contracts used to drive the IAM subscribers (slice plan §1): #8 and #46 (BC-04),
// #39 (BC-14). Only their frozen contracts are needed, no upstream module.
dependencies {
  "testImplementation"(project(":job-seeker-profile-contracts"))
  "testImplementation"(project(":back-office-contracts"))
}
