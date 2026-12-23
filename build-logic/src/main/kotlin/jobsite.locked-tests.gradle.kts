// tests-* projects: kernel, architecture, module acceptance/integration, system (Foundations §1.2, §10).
import info.solidsoft.gradle.pitest.PitestPluginExtension

plugins { id("jobsite.java-base") }

dependencies {
  "testImplementation"(project(":building-blocks-testing"))
  "testImplementation"(platform(lib("testcontainers-bom")))
  "testImplementation"(lib("awaitility"))
}

val isAcceptance = name.startsWith("tests-") && name.endsWith("-acceptance")
val isIntegration = name.startsWith("tests-") && name.endsWith("-integration")

if (isIntegration) {
  val m = name.removePrefix("tests-").removeSuffix("-integration")
  dependencies {
    "testImplementation"(project(":$m-infrastructure"))
    "testImplementation"(project(":$m-api"))
    "testImplementation"(lib("spring-security-test"))
  }
}

if (isAcceptance) {
  val m = name.removePrefix("tests-").removeSuffix("-acceptance")
  val pkg = packageOf(m)
  dependencies { "testImplementation"(project(":$m-application")) }

  // PIT (gate.sh mutation BC): mutates <m>-domain + <m>-application, killed by the locked
  // acceptance tests plus the builder's unit tests of those two projects (Foundations §10.7, FND-Q10).
  apply(plugin = "info.solidsoft.pitest")
  val sourceSets = the<SourceSetContainer>()
  val pitUnit = sourceSets.create("pitUnit") {
    java.srcDir(rootDir.resolve("src/modules/$m/domain/src/test/java"))
    java.srcDir(rootDir.resolve("src/modules/$m/application/src/test/java"))
    resources.srcDir(rootDir.resolve("src/modules/$m/domain/src/test/resources"))
    resources.srcDir(rootDir.resolve("src/modules/$m/application/src/test/resources"))
  }
  configurations["pitUnitImplementation"].extendsFrom(configurations["testImplementation"])
  configurations["pitUnitRuntimeOnly"].extendsFrom(configurations["testRuntimeOnly"])
  dependencies { "pitUnitImplementation"(lib("spring-boot-starter-test")) }
  // The pitUnit tests run under PIT only; their normal home is :<m>-domain:test / :<m>-application:test.

  listOf(":$m-domain", ":$m-application").forEach { evaluationDependsOn(it) }
  val mutableJars = listOf(":$m-domain", ":$m-application").map { p -> project(p).tasks.named<Jar>("jar") }
  configure<PitestPluginExtension> {
    pitestVersion = ver("pitest")
    junit5PluginVersion = ver("pitest-junit5")
    targetClasses = setOf("org.jobsite.$pkg.domain.*", "org.jobsite.$pkg.application.*")
    targetTests = setOf("org.jobsite.$pkg.*")
    testSourceSets = setOf(sourceSets["test"], pitUnit)
    additionalMutableCodePaths = mutableJars.map { it.get().archiveFile.get().asFile }
    mutationThreshold = if (m in CORE_MODULES) 80 else 70
    outputFormats = setOf("HTML", "XML")
    timestampedReports = false
    exportLineCoverage = true
  }
  tasks.named("pitest") { mutableJars.forEach { dependsOn(it) } }
}

if (name == "tests-kernel") {
  // PIT (gate.sh mutation KERNEL): mutates building-blocks-kernel + building-blocks-application,
  // killed by the locked unit tests in tests/kernel (src/test) plus the builder's own unit tests of
  // those two projects. Infrastructure/testing are not mutated (Foundations §10.6 scope:
  // domain + application). The integration source set (Testcontainers) is not part of PIT.
  apply(plugin = "info.solidsoft.pitest")
  val bbProjects = listOf(":building-blocks-kernel", ":building-blocks-application")
  val sourceSets = the<SourceSetContainer>()
  val pitUnit = sourceSets.create("pitUnit") {
    java.srcDir(rootDir.resolve("src/building-blocks/kernel/src/test/java"))
    java.srcDir(rootDir.resolve("src/building-blocks/application/src/test/java"))
    resources.srcDir(rootDir.resolve("src/building-blocks/kernel/src/test/resources"))
    resources.srcDir(rootDir.resolve("src/building-blocks/application/src/test/resources"))
  }
  configurations["pitUnitImplementation"].extendsFrom(configurations["testImplementation"])
  configurations["pitUnitRuntimeOnly"].extendsFrom(configurations["testRuntimeOnly"])
  dependencies { "pitUnitImplementation"(project(":building-blocks-application")) }
  // The pitUnit tests run under PIT only; their normal home is :building-blocks-*:test.

  bbProjects.forEach { evaluationDependsOn(it) }
  val mutableJars = bbProjects.map { p -> project(p).tasks.named<Jar>("jar") }
  configure<PitestPluginExtension> {
    pitestVersion = ver("pitest")
    junit5PluginVersion = ver("pitest-junit5")
    targetClasses =
      setOf(
        "org.jobsite.buildingblocks.contracts.*",
        "org.jobsite.buildingblocks.domain.*",
        "org.jobsite.buildingblocks.sharedkernel.*",
        "org.jobsite.buildingblocks.application.*",
      )
    targetTests = setOf("org.jobsite.kernel.*", "org.jobsite.buildingblocks.*")
    testSourceSets = setOf(sourceSets["test"], pitUnit)
    additionalMutableCodePaths = mutableJars.map { it.get().archiveFile.get().asFile }
    mutationThreshold = 70
    outputFormats = setOf("HTML", "XML")
    timestampedReports = false
    exportLineCoverage = true
  }
  tasks.named("pitest") { mutableJars.forEach { dependsOn(it) } }
}
