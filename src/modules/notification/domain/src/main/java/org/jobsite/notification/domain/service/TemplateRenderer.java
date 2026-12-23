package org.jobsite.notification.domain.service;

import java.util.Map;
import java.util.regex.Matcher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.Placeholders;
import org.jobsite.notification.domain.model.RenderedMessage;

/** Fills {@code {{name}}} placeholders; email bodies are HTML-escaped (once, here). */
public final class TemplateRenderer {

  /** A missing parameter fails (the delivery is FAILED, not retried). */
  public Result<RenderedMessage> render(NotificationTemplate template, Map<String, String> params) {
    return render(template, params, false);
  }

  /** Like {@link #render} but a missing parameter is an empty text (display of stored items). */
  public RenderedMessage renderLenient(NotificationTemplate template, Map<String, String> params) {
    return render(template, params, true).value();
  }

  private Result<RenderedMessage> render(
      NotificationTemplate template, Map<String, String> params, boolean lenient) {
    boolean escape = template.channel() == Channel.EMAIL;
    Result<String> body = fill(template.body(), params, escape, lenient);
    if (body.isFailure()) {
      return Result.failure(body.error());
    }
    String subject = null;
    if (template.subject() != null) {
      Result<String> s = fill(template.subject(), params, false, lenient);
      if (s.isFailure()) {
        return Result.failure(s.error());
      }
      subject = s.value();
    }
    return Result.success(new RenderedMessage(subject, body.value()));
  }

  private static Result<String> fill(
      String text, Map<String, String> params, boolean escape, boolean lenient) {
    Matcher m = Placeholders.PATTERN.matcher(text);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      String name = m.group(1);
      String value = params.get(name);
      if (value == null) {
        if (!lenient) {
          return Result.failure(NotificationErrors.paramMissing(name));
        }
        value = "";
      }
      m.appendReplacement(out, Matcher.quoteReplacement(escape ? escapeHtml(value) : value));
    }
    m.appendTail(out);
    return Result.success(out.toString());
  }

  /** Escapes the five HTML-significant characters. */
  public static String escapeHtml(String value) {
    StringBuilder b = new StringBuilder(value.length() + 16);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '&' -> b.append("&amp;");
        case '<' -> b.append("&lt;");
        case '>' -> b.append("&gt;");
        case '"' -> b.append("&quot;");
        case '\'' -> b.append("&#39;");
        default -> b.append(c);
      }
    }
    return b.toString();
  }
}
