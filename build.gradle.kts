// Root project: aggregate gate tasks and per-module coverage verification (Foundations §10.6, §10.7).
// Gradle output of every project goes to out/<project>/ (see settings.gradle.kts); never to build/.

plugins {
  base
  jacoco
}

jacoco { toolVersion = libs.versions.jacoco.get() }

evaluationDependsOnChildren()

val modules = subprojects.map { it.name }.filter { it.endsWith("-domain") }.map { it.removeSuffix("-domain") }

fun testTasksOf(paths: List<String>): List<Test> =
  paths.mapNotNull { findProject(it) }.flatMap { it.tasks.withType<Test>().toList() }
    // Opt-in suites (Q-BC01-P07: keycloakTest) are not part of gate all, so not of coverage either.
    .filter { it.name != "keycloakTest" }

fun mainOutput(path: String) = project(path).the<SourceSetContainer>()["main"]

fun registerCoverage(taskName: String, classProjects: List<String>, testProjects: List<String>) =
  tasks.register<JacocoCoverageVerification>(taskName) {
    group = "verification"
    description = "LINE coverage >= 85% on ${classProjects.joinToString()} from the tests of ${testProjects.joinToString()}"
    val tests = testTasksOf(testProjects)
    dependsOn(tests)
    classDirectories.from(classProjects.map { mainOutput(it).output.classesDirs })
    sourceDirectories.from(classProjects.map { mainOutput(it).allJava.srcDirs })
    executionData.from(
      files(tests.map { it.extensions.getByType<JacocoTaskExtension>().destinationFile }).filter { it.exists() }
    )
    violationRules {
      rule {
        limit {
          counter = "LINE"
          value = "COVEREDRATIO"
          minimum = "0.85".toBigDecimal()
        }
      }
    }
    val classes = classDirectories.asFileTree.matching { include("**/*.class"); exclude("**/package-info.class") }
    onlyIf("production classes exist") {
      val present = !classes.isEmpty
      if (!present) logger.lifecycle("COVERAGE $taskName: 0 production classes in ${classProjects.joinToString()} - nothing to verify")
      present
    }
    doFirst {
      if (executionData.isEmpty) {
        throw GradleException("COVERAGE $taskName: production classes exist but no JaCoCo execution data (no tests ran) - 0% coverage")
      }
      logger.lifecycle("COVERAGE $taskName: ${classes.files.size} classes, execution data: ${executionData.files.joinToString { it.name }}")
    }
  }

val coverageTasks =
  modules.map { m ->
    registerCoverage(
      "moduleCoverage-$m",
      listOf(":$m-domain", ":$m-application"),
      listOf(":$m-domain", ":$m-application", ":$m-infrastructure", ":$m-api", ":tests-$m-acceptance", ":tests-$m-integration"),
    )
  } +
    registerCoverage(
      "moduleCoverage-building-blocks",
      listOf(":building-blocks-kernel", ":building-blocks-application"),
      listOf(":building-blocks-kernel", ":building-blocks-application", ":tests-kernel"),
    )

fun isIntegrationProject(p: Project) = (p.name.startsWith("tests-") && p.name.endsWith("-integration")) || p.name == "tests-system"

tasks.register("gateUnit") {
  group = "verification"
  description = "gate.sh unit: every unit/acceptance test, without architecture, integration and system tests"
  dependsOn(
    subprojects.filter { it.name != "tests-architecture" && !isIntegrationProject(it) }.mapNotNull { it.tasks.findByName("test") }
  )
}

tasks.register("gateIntegration") {
  group = "verification"
  description = "gate.sh integration: every :tests-*-integration:test plus :tests-kernel:integrationTest"
  dependsOn(subprojects.filter { isIntegrationProject(it) && it.name != "tests-system" }.mapNotNull { it.tasks.findByName("test") })
  dependsOn(":tests-kernel:integrationTest")
}

tasks.register("gateCoverage") {
  group = "verification"
  description = "gate.sh coverage: every moduleCoverage-* task"
  dependsOn(coverageTasks)
}
