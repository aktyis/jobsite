import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

/** Access to gradle/libs.versions.toml from precompiled script plugins. */
val Project.catalog: VersionCatalog
  get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun Project.lib(alias: String): Provider<MinimalExternalModuleDependency> =
  catalog.findLibrary(alias).orElseThrow { IllegalArgumentException("no library '$alias' in libs.versions.toml") }

fun Project.ver(alias: String): String =
  catalog.findVersion(alias).orElseThrow { IllegalArgumentException("no version '$alias'") }.requiredVersion

/** Module folder of a layer project: ':taxonomy-domain' -> 'taxonomy'. */
fun Project.moduleFolder(layerSuffix: String): String = name.removeSuffix("-$layerSuffix")

/** Java package segment of a module folder: 'job-posting' -> 'jobposting' (Foundations §3.1). */
fun packageOf(folder: String): String = folder.replace("-", "")

/** Core modules with the higher mutation threshold (Foundations §1.1, §10.6). */
val CORE_MODULES = setOf("cv-job-analysis", "matching")
