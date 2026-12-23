plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters onto the BC-05 and BC-02 public APIs (package §9.2); BC-08 #35 and BC-05 #21d records.
  implementation(project(":employer-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":partner-integration-contracts"))
  // Micrometer counter jobposting_partner_import_rejected_total (G-XQ-41).
  implementation(libs.spring.boot.starter.actuator)

  // Builder-owned persistence and host-composition ITs (PostgreSQL Testcontainer; BC-08 imported
  // to prove the two modules boot together, P3-BC08-HOST).
  testImplementation(project(":building-blocks-testing"))
  testImplementation(project(":partner-integration-infrastructure"))
  testImplementation(project(":content-contracts"))
}
