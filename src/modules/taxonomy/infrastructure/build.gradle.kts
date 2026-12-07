plugins { id("jobsite.infrastructure") }

dependencies {
  // Builder-owned persistence ITs (PostgreSQL Testcontainer, REST via MockMvc).
  testImplementation(project(":building-blocks-testing"))
  testImplementation(project(":taxonomy-api"))
  testImplementation(libs.spring.security.test)
  testImplementation(libs.awaitility)
}
