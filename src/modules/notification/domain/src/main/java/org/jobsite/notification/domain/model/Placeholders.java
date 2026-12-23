package org.jobsite.notification.domain.model;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The {@code {{name}}} placeholder syntax of templates. */
public final class Placeholders {

  /** Group 1 is the placeholder name. */
  public static final Pattern PATTERN = Pattern.compile("\\{\\{\\s*([^{}\\s]+)\\s*}}");

  private Placeholders() {}

  /** The names used in a text, in order of appearance. */
  public static Set<String> namesIn(String text) {
    Set<String> names = new LinkedHashSet<>();
    if (text != null) {
      Matcher m = PATTERN.matcher(text);
      while (m.find()) {
        names.add(m.group(1));
      }
    }
    return names;
  }
}
