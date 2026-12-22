plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-02, BC-05 and BC-09 public APIs (package section 9.2).
  implementation(project(":taxonomy-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":activity-tracking-contracts"))
  implementation(project(":application-tracking-contracts"))

  // Builder-owned persistence and host-composition tests (PostgreSQL Testcontainer).
  testImplementation(project(":building-blocks-testing"))
}
