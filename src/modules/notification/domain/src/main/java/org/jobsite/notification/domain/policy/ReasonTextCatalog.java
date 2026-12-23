package org.jobsite.notification.domain.policy;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.NotificationType;

/**
 * The text shown for a job suspension reason code (Q-BC15-P06). The stored param is the code; the
 * text is chosen at render time in the recipient's language.
 */
public final class ReasonTextCatalog {

  private static final Map<String, String[]> TEXTS =
      Map.of(
          "INAPPROPRIATE_CONTENT",
          new String[] {
            "The posting contains inappropriate content.", "الإعلان يحتوي على محتوى غير لائق."
          },
          "MISLEADING_OR_FRAUDULENT",
          new String[] {"The posting is misleading or fraudulent.", "الإعلان مضلل أو احتيالي."},
          "DISCRIMINATORY_REQUIREMENT",
          new String[] {
            "The posting contains a discriminatory requirement.", "الإعلان يتضمن شرطا تمييزيا."
          },
          "POLITICALLY_SENSITIVE_CONTENT",
          new String[] {
            "The posting contains politically sensitive content.",
            "الإعلان يحتوي على محتوى سياسي حساس."
          },
          "LABOR_LAW_VIOLATION",
          new String[] {"The posting violates the labor law.", "الإعلان يخالف قانون العمل."},
          "POLICY_VIOLATION",
          new String[] {"The posting violates the platform rules.", "الإعلان يخالف قواعد المنصة."});

  private static final String[] OTHER = {
    "The posting was suspended by a moderator.", "تم تعليق الإعلان من قبل المشرف."
  };

  private ReasonTextCatalog() {}

  /** The text of a reason code; an unknown code gets a general text. */
  public static String text(String code, Language language) {
    String[] pair = code == null ? OTHER : TEXTS.getOrDefault(code, OTHER);
    return language == Language.EN ? pair[0] : pair[1];
  }

  /** The params as the template sees them: the suspension code becomes its text. */
  public static Map<String, String> forRendering(
      NotificationType type, Map<String, String> params, Language language) {
    if (type != NotificationType.JOB_SUSPENDED || !params.containsKey("reason")) {
      return params;
    }
    Map<String, String> copy = new HashMap<>(params);
    copy.put("reason", text(params.get("reason"), language));
    return copy;
  }
}
