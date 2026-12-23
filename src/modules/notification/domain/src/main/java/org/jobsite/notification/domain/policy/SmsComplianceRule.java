package org.jobsite.notification.domain.policy;

import org.jobsite.buildingblocks.sharedkernel.Language;

/** A non-essential SMS ends with the localized opt-out text; an essential one is unchanged. */
public final class SmsComplianceRule {

  private static final String OPT_OUT_AR = "لإلغاء الاشتراك أرسل STOP";
  private static final String OPT_OUT_EN = "Reply STOP to unsubscribe";

  private SmsComplianceRule() {}

  /** The body to send. */
  public static String finalizeBody(String body, boolean essential, Language language) {
    if (essential) {
      return body;
    }
    return body + " " + (language == Language.EN ? OPT_OUT_EN : OPT_OUT_AR);
  }
}
