package org.jobsite.notification.api;

import java.util.Locale;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** The display language of a request: the first supported tag of Accept-Language, else AR. */
final class Languages {

  private Languages() {}

  static Language fromHeader(String acceptLanguage) {
    if (acceptLanguage != null) {
      for (String part : acceptLanguage.split(",", -1)) {
        String tag = part.split(";", -1)[0].trim().toLowerCase(Locale.ROOT);
        if (tag.startsWith("en")) {
          return Language.EN;
        }
        if (tag.startsWith("ar")) {
          return Language.AR;
        }
      }
    }
    return Language.AR;
  }
}
