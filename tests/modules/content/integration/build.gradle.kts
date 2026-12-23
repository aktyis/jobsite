plugins { id("jobsite.locked-tests") }

dependencies {
  // WireMock CMS (Strapi v4 REST shape) for HeadlessCmsContentReader: T-BC06-I02, I05, I06 and the
  // content reads of I03, I07 (Q-BC06-PL-16/17).
  testImplementation(libs.wiremock.standalone)
}
