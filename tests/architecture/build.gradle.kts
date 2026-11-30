// :tests-architecture — ArchUnit tests of Foundations §4 (written in Phase 1 step 1.2).
// Sees every production project so the rules import the real classes.
plugins { id("jobsite.locked-tests") }

dependencies {
  testImplementation(libs.archunit)
  rootProject.subprojects
    .filter { it.projectDir.startsWith(rootDir.resolve("src")) }
    .forEach { testImplementation(project(it.path)) }
}
