plugins { id("jobsite.infrastructure") }

dependencies {
  // Adapters over the upstream contracts.api (package §7.1; R10: infrastructure.adapter only).
  implementation(project(":identity-access-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":document-language-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
  // Micrometer gauge/counter of the deletion reconciler (plan S8).
  implementation(libs.spring.boot.starter.actuator)
  testImplementation(project(":building-blocks-testing"))
}
