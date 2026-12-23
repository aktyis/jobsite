package org.jobsite.content.infrastructure.adapter;

import java.util.List;
import java.util.Set;
import org.jobsite.content.domain.policy.EmbedHostPolicy;
import org.jobsite.content.domain.port.RichTextSanitizer;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

/**
 * {@link RichTextSanitizer} on the OWASP Java HTML Sanitizer (INV-06, U08). Allow-list: {@code p,
 * br, strong, b, em, i, u, ul, ol, li, blockquote, h2-h4, a[href], img[src, alt]}; URLs only http,
 * https and mailto (so every {@code javascript:} URL, plain, mixed case or entity-encoded, is
 * dropped); {@code iframe[src]} only when the src passes {@link EmbedHostPolicy} (https, exact
 * allow-listed host, no user info), and an iframe whose src is rejected is dropped entirely.
 * Scripts, styles, {@code on*} handlers, {@code embed}, {@code object} and {@code param} never
 * pass. Pure and thread-safe.
 */
public final class OwaspRichTextSanitizer implements RichTextSanitizer {

  private final PolicyFactory policy;

  public OwaspRichTextSanitizer(Set<String> embedAllowedHosts) {
    EmbedHostPolicy embeds = new EmbedHostPolicy(embedAllowedHosts);
    this.policy =
        new HtmlPolicyBuilder()
            .allowElements(
                "p",
                "br",
                "strong",
                "b",
                "em",
                "i",
                "u",
                "ul",
                "ol",
                "li",
                "blockquote",
                "h2",
                "h3",
                "h4",
                "a",
                "img")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href")
            .onElements("a")
            .allowAttributes("src", "alt")
            .onElements("img")
            .allowAttributes("alt", "title")
            .onElements("img")
            .allowElements(
                (elementName, attrs) -> hasAttribute(attrs, "src") ? elementName : null, "iframe")
            .allowAttributes("src")
            .matching((elementName, attributeName, value) -> embeds.allows(value) ? value : null)
            .onElements("iframe")
            .allowAttributes("title", "width", "height", "allowfullscreen")
            .onElements("iframe")
            .toFactory();
  }

  private static boolean hasAttribute(List<String> attrs, String name) {
    for (int i = 0; i + 1 < attrs.size(); i += 2) {
      if (name.equals(attrs.get(i))) {
        return true;
      }
    }
    return false;
  }

  @Override
  public String sanitize(String html) {
    return html == null ? "" : policy.sanitize(html);
  }
}
