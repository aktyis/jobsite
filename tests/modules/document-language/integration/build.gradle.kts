plugins { id("jobsite.locked-tests") }

dependencies {
  // AccountDeletionRequested (#8) envelopes for T-BC03-I05.
  testImplementation(project(":job-seeker-profile-contracts"))
  // S3 adapter on MinIO (Q-BC03-PL-03): T-BC03-I02, I03 (S3 variant), I04.
  testImplementation(libs.testcontainers.minio)
  testImplementation(platform(libs.aws.sdk.bom))
  testImplementation(libs.aws.sdk.s3)
}
