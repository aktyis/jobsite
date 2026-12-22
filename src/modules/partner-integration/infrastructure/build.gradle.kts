plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto BC-07 (schema compliance) and BC-06 (onboarding guide) public APIs (package §9.2).
  implementation(project(":job-posting-contracts"))
  implementation(project(":content-contracts"))
  implementation(libs.commons.csv)
}
