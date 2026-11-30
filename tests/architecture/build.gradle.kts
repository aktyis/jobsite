// :tests-architecture — ArchUnit tests of Foundations §3, §4 and §6.4 (Phase 1 step 1.2).
// Sees every production project so the rules import the real classes.
plugins { id("jobsite.locked-tests") }

evaluationDependsOn(":host")

val hostMainOutput = rootProject.project(":host").the<SourceSetContainer>()["main"].output

dependencies {
  testImplementation(libs.archunit)
  rootProject.subprojects
    .filter { it.projectDir.startsWith(rootDir.resolve("src")) }
    .forEach { testImplementation(project(it.path)) }

  // Only for the deliberately broken / good fixture classes under org.jobsite.archfixture
  // (they must reference the framework types the rules forbid). Never production code.
  testImplementation(libs.spring.boot.starter.web)
  testImplementation(libs.spring.boot.starter.data.jpa)
  testImplementation(libs.spring.boot.starter.security)

  // :host disables its plain jar (only bootJar), so its classes would be missing from the
  // runtime classpath; import them from the class directories instead (R11 needs the host).
  testRuntimeOnly(hostMainOutput)
}

tasks.test {
  // The migration rules (R22, R23) scan files below the repository root.
  systemProperty("jobsite.rootDir", rootDir.absolutePath)
  inputs.files(
      fileTree(rootDir.resolve("src")) {
        include("**/*.sql")
        exclude("**/out/**")
      }
    )
    .withPropertyName("sqlFiles")
    .withPathSensitivity(PathSensitivity.RELATIVE)
  // Module folders define module -> schema (Foundations §2.1, §3.5).
  inputs.property("moduleFolders", rootDir.resolve("src/modules").list().orEmpty().sorted().joinToString(","))
}
