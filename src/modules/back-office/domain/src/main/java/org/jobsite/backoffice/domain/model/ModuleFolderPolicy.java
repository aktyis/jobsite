package org.jobsite.backoffice.domain.model;

import java.util.List;

/**
 * The module folders of Foundations section 2.1: the first segment of a setting key must be one of
 * them (G-XQ-15). Local to BC-14 because the kernel has no {@code ModuleFolders} (plan G8). It
 * lives in {@code model} because {@link SettingKey} uses it and the model must not see {@code
 * policy} (R13).
 */
public final class ModuleFolderPolicy {

  private static final List<String> FOLDERS =
      List.of(
          "identity-access",
          "taxonomy",
          "document-language",
          "job-seeker-profile",
          "employer",
          "content",
          "job-posting",
          "partner-integration",
          "cv-job-analysis",
          "activity-tracking",
          "matching",
          "job-discovery",
          "application-tracking",
          "back-office",
          "notification");

  private ModuleFolderPolicy() {}

  /** All 15 folders. */
  public static List<String> folders() {
    return FOLDERS;
  }

  public static boolean contains(String folder) {
    return folder != null && FOLDERS.contains(folder);
  }
}
