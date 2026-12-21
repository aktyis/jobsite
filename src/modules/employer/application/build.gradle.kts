plugins { id("jobsite.application") }

dependencies {
  // employer.UserAccountActivatedHandler consumes BC-01 #45 UserAccountActivated (CX-01).
  implementation(project(":identity-access-contracts"))
  testImplementation(project(":building-blocks-testing"))
}
