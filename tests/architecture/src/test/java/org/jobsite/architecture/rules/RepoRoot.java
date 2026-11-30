package org.jobsite.architecture.rules;

import java.nio.file.Files;
import java.nio.file.Path;

/** Repository root: system property {@code jobsite.rootDir} (set by Gradle) or a parent search. */
public final class RepoRoot {
  private RepoRoot() {}

  public static Path get() {
    String prop = System.getProperty("jobsite.rootDir");
    if (prop != null && !prop.isBlank()) {
      return Path.of(prop).toAbsolutePath().normalize();
    }
    Path dir = Path.of("").toAbsolutePath();
    while (dir != null) {
      if (Files.isRegularFile(dir.resolve("settings.gradle.kts"))
          && Files.isDirectory(dir.resolve("src/modules"))) {
        return dir;
      }
      dir = dir.getParent();
    }
    throw new IllegalStateException("repository root not found; set -Djobsite.rootDir");
  }
}
