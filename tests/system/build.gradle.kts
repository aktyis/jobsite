// :tests-system — Phase 4 system / saga tests (Foundations §10.1: T-SYS-##, full host + Testcontainers).
// Boots the real org.jobsite.host.JobSiteApplication on Testcontainers PostgreSQL + MinIO.
// Not part of gate.sh unit/integration (root build.gradle.kts excludes tests-system); run it with
//   ./gradlew :tests-system:test
plugins { id("jobsite.locked-tests") }

evaluationDependsOn(":host")

// :host disables its plain jar (only bootJar), so its classes and application*.yml come from the
// class/resource directories, as in :tests-architecture.
val hostMainOutput = rootProject.project(":host").the<SourceSetContainer>()["main"].output

dependencies {
  testImplementation(hostMainOutput)
  // The host's compile classpath: every production project under src/ (except the test fixtures).
  rootProject.subprojects
    .filter { it.projectDir.startsWith(rootDir.resolve("src")) && it.name != "host" && it.name != "building-blocks-testing" }
    .forEach { testImplementation(project(it.path)) }
  testImplementation(libs.spring.boot.starter.actuator)
  testImplementation(libs.spring.boot.starter.web)
  testImplementation(libs.springdoc.openapi)
  testRuntimeOnly(libs.postgresql)

  // DLS on its S3 adapter against MinIO (Q-BC03-PL-03), as the BC-03 integration tests do.
  testImplementation(libs.testcontainers.minio)
  testImplementation(platform(libs.aws.sdk.bom))
  testImplementation(libs.aws.sdk.s3)
}

tasks.named<Test>("test") {
  dependsOn(":host:classes")
  // Fresh containers, one Spring context: the suite is slow but small.
  maxParallelForks = 1
}
