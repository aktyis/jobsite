package org.jobsite.buildingblocks.application;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Identity of a module (Foundations §2.1, §5.5; K-46): its folder name.
 *
 * @param folder lower-case words separated by single dashes, e.g. {@code "job-posting"}
 */
public record ModuleId(String folder) {

  private static final Pattern FOLDER = Pattern.compile("^[a-z]+(-[a-z]+)*$");

  /** Validates the folder (K-46). */
  public ModuleId {
    Objects.requireNonNull(folder, "folder");
    if (!FOLDER.matcher(folder).matches()) {
      throw new IllegalArgumentException(
          "module folder must match " + FOLDER.pattern() + ", was '" + folder + "'");
    }
  }

  /** The PostgreSQL schema: the folder with dashes replaced by underscores (§3.5). */
  public String schema() {
    return folder.replace('-', '_');
  }

  @Override
  public String toString() {
    return folder;
  }
}
