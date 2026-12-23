plugins { id("jobsite.infrastructure") }

dependencies {
  // JwtDecoder / NimbusJwtEncoder of the LocalExternalIdentityProvider (Q-BC01-P03); BCrypt.
  implementation(libs.spring.boot.starter.oauth2.resource.server)
  testImplementation(project(":building-blocks-testing"))
}
