plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-03, BC-04, BC-05 and BC-07 public APIs (package section 9.2).
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":document-language-contracts"))

  // Builder-owned persistence, adapter and host-composition tests (PostgreSQL Testcontainer).
  testImplementation(project(":building-blocks-testing"))
}
