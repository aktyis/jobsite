plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the eight owner modules' public APIs (package section 9.2).
  implementation(project(":job-seeker-profile-contracts"))
  implementation(project(":employer-contracts"))
  implementation(project(":job-posting-contracts"))
  implementation(project(":matching-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":identity-access-contracts"))
  implementation(project(":partner-integration-contracts"))
  implementation(project(":activity-tracking-contracts"))

  // Gauge of the oldest verification queue entry (Micrometer; optional at run time).
  implementation(libs.spring.boot.starter.actuator)

  // Builder-owned persistence, adapter and host-composition tests (PostgreSQL Testcontainer).
  testImplementation(project(":building-blocks-testing"))
}
