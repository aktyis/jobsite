plugins { id("jobsite.infrastructure") }

dependencies {
  // Read adapters onto the BC-01 ContactLookup, BC-05 EmployerMembershipReader and BC-07
  // JobPostingReader public APIs (package section 9.2).
  implementation(project(":identity-access-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":job-posting-contracts"))

  // Builder-owned persistence, adapter and host-composition tests (PostgreSQL Testcontainer).
  testImplementation(project(":building-blocks-testing"))
}
