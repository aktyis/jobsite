plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-01 / BC-02 / BC-03 public APIs (package §9.2).
  implementation(project(":identity-access-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":document-language-contracts"))
}
