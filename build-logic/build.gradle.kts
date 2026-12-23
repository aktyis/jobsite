plugins { `kotlin-dsl` }

// Keep Gradle output out of the pipeline state directory jobsite/build/ (BUILD_ORCHESTRATOR §3).
layout.buildDirectory = file("../out/build-logic")

dependencies {
  implementation(libs.spring.boot.gradle.plugin)
  implementation(libs.spotless.gradle.plugin)
  implementation(libs.errorprone.gradle.plugin)
  implementation(libs.pitest.gradle.plugin)
}
