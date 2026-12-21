package org.jobsite.jobseekerprofile.api;

import java.util.Locale;
import org.springframework.context.support.ResourceBundleMessageSource;

/** BC-04 texts in {@code ar} and {@code en}: field error messages and enum labels. */
final class ApiMessages {

  private static final Locale ARABIC = Locale.forLanguageTag("ar");
  private static final ResourceBundleMessageSource MESSAGES = new ResourceBundleMessageSource();

  static {
    MESSAGES.setBasename("org/jobsite/jobseekerprofile/api/messages");
    MESSAGES.setDefaultEncoding("UTF-8");
    MESSAGES.setFallbackToSystemLocale(false);
  }

  private ApiMessages() {}

  /** {@code ar} for Arabic callers, otherwise {@code en}. */
  static Locale of(Locale requested) {
    return requested != null && "ar".equals(requested.getLanguage()) ? ARABIC : Locale.ENGLISH;
  }

  static String text(String key, String fallback, Locale locale) {
    return MESSAGES.getMessage(key, null, fallback, of(locale));
  }
}
