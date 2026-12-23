package org.jobsite.notification.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

/** The name of a template, lower case with hyphens ({@code ^[a-z][a-z0-9-]*$}). */
public record TemplateKey(String value) {

  private static final Pattern FORMAT = Pattern.compile("^[a-z][a-z0-9-]*$");

  public TemplateKey {
    Objects.requireNonNull(value, "value");
    if (!FORMAT.matcher(value).matches() || value.length() > 64) {
      throw new IllegalArgumentException("template key must match " + FORMAT.pattern());
    }
  }

  @Override
  public String toString() {
    return value;
  }
}
