plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-02, 03, 05, 06, 07, 09 and 11 public APIs (package section 9.2).
  implementation(project(":taxonomy-contracts"))
  implementation(project(":document-language-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":content-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":matching-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
  implementation(project(":job-seeker-profile-contracts"))

  // Builder-owned persistence, adapter and host-composition tests (PostgreSQL Testcontainer).
  testImplementation(project(":building-blocks-testing"))
}
