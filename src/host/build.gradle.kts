// :host — composition root: depends on every production project under src/ (Foundations §1.2).
plugins { id("jobsite.spring-boot-app") }

dependencies {
  rootProject.subprojects
    .filter { it != project && it.name != "building-blocks-testing" && it.projectDir.startsWith(rootDir.resolve("src")) }
    .forEach { implementation(project(it.path)) }
  implementation(libs.flyway.core) // interim per-schema migrations (InterimSchemaMigrationConfiguration)
  runtimeOnly(libs.flyway.postgresql)
}
