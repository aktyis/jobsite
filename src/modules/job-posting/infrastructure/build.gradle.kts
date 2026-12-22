plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-05 and BC-02 public APIs (package §9.2); BC-08 #35 and BC-05 #21d records.
  implementation(project(":employer-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":partner-integration-contracts"))
}
