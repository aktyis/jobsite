plugins { id("jobsite.infrastructure") }

dependencies {
  // JwtDecoder / NimbusJwtEncoder of the LocalExternalIdentityProvider (Q-BC01-P03); BCrypt.
  implementation(libs.spring.boot.starter.oauth2.resource.server)
  // JWTParser reads the sid claim of the Keycloak access token (P3-PH5-C).
  implementation(libs.nimbus.jose.jwt)
  testImplementation(project(":building-blocks-testing"))
}
