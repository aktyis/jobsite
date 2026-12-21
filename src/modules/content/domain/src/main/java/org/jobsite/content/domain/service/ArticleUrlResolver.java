package org.jobsite.content.domain.service;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * INV-13: the public URL of a visible article with that slug, help first, then news; the URL
 * language follows the language fallback: {@code {base}/{lang}/help|news/{slug}}.
 */
public final class ArticleUrlResolver {

  private ArticleUrlResolver() {}

  public static Optional<URI> resolve(
      String slug, Language requested, ContentReader reader, URI publicBaseUrl) {
    if (slug == null || slug.isBlank()) {
      return Optional.empty();
    }
    for (Language l : LanguageFallbackPolicy.order(requested)) {
      if (reader.findHelpBySlug(slug, l).filter(ContentVisibilityPolicy::isVisible).isPresent()) {
        return Optional.of(url(publicBaseUrl, l, "help", slug));
      }
    }
    for (Language l : LanguageFallbackPolicy.order(requested)) {
      if (reader.findNewsBySlug(slug, l).filter(ContentVisibilityPolicy::isVisible).isPresent()) {
        return Optional.of(url(publicBaseUrl, l, "news", slug));
      }
    }
    return Optional.empty();
  }

  static URI url(URI base, Language language, String type, String slug) {
    String root = base.toString();
    if (root.endsWith("/")) {
      root = root.substring(0, root.length() - 1);
    }
    String segment = URLEncoder.encode(slug, StandardCharsets.UTF_8).replace("+", "%20");
    return URI.create(
        root + "/" + language.name().toLowerCase(Locale.ROOT) + "/" + type + "/" + segment);
  }
}
