plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-02, BC-03, BC-04 and BC-07 public APIs (package section 9.2) and the
  // consumed event records (BC-04, BC-07, BC-02, BC-14).
  implementation(project(":taxonomy-contracts"))
  implementation(project(":document-language-contracts"))
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":back-office-contracts"))

  // Builder-owned persistence and host-composition tests (PostgreSQL Testcontainer; BC-04 imported
  // to prove the two modules boot together).
  testImplementation(project(":building-blocks-testing"))
  testImplementation(project(":job-seeker-profile-infrastructure"))
  testImplementation(project(":content-contracts"))
  testImplementation(project(":identity-access-contracts"))
}
