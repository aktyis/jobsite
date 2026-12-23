plugins { id("jobsite.infrastructure") }

dependencies {
  // TikaContentTypeDetector, TikaTesseractExtractionEngine (Q-BC03-PL-04).
  implementation(libs.tika.core)
  implementation(libs.tika.parsers)
  // S3BlobStorage, S3PresignedUrlIssuer (Q-BC03-PL-03).
  implementation(platform(libs.aws.sdk.bom))
  implementation(libs.aws.sdk.s3)
  testImplementation(project(":building-blocks-testing"))
}
