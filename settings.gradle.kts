// JobSite — Gradle multi-project (Foundations §1.2).
//
// IMPORTANT: the folder build/ at the repository root is the pipeline state directory
// (state.json, BUILD_LOG.md, gates/, locks/ ...). Gradle must never write into it, so every
// project's build directory is redirected to out/<project-name>/ below.

pluginManagement { includeBuild("build-logic") }

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories { mavenCentral() }
}

rootProject.name = "jobsite"

gradle.beforeProject {
  val dirName = if (this == rootProject) "root" else name
  layout.buildDirectory = rootDir.resolve("out/$dirName")
}

fun includeAt(projectName: String, dir: String) {
  include(":$projectName")
  project(":$projectName").projectDir = file(dir)
}

// Shared kernel (FND-Q19: four subprojects)
includeAt("building-blocks-kernel", "src/building-blocks/kernel")
includeAt("building-blocks-application", "src/building-blocks/application")
includeAt("building-blocks-infrastructure", "src/building-blocks/infrastructure")
includeAt("building-blocks-testing", "src/building-blocks/testing")

// Modules: a module takes part in the build once its layer folders have a build.gradle.kts.
// Folders follow build/state.json -> modules[].folder. Later phases enable a module by adding
// the five build files (plus tests/modules/<m>/{acceptance,integration}/build.gradle.kts).
val layers = listOf("domain", "application", "infrastructure", "api", "contracts")
val enabledModules =
  file("src/modules").listFiles().orEmpty()
    .filter { it.isDirectory && it.resolve("domain/build.gradle.kts").isFile }
    .map { it.name }
    .sorted()

enabledModules.forEach { m ->
  layers.forEach { layer -> includeAt("$m-$layer", "src/modules/$m/$layer") }
  listOf("acceptance", "integration").forEach { kind ->
    if (file("tests/modules/$m/$kind/build.gradle.kts").isFile) {
      includeAt("tests-$m-$kind", "tests/modules/$m/$kind")
    }
  }
}

// Host (composition root) and test suites
includeAt("host", "src/host")
includeAt("tests-kernel", "tests/kernel")
includeAt("tests-architecture", "tests/architecture")
if (file("tests/system/build.gradle.kts").isFile) includeAt("tests-system", "tests/system")
