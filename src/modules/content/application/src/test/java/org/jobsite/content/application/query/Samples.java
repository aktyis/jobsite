package org.jobsite.content.application.query;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;

/** Test data builders. */
public final class Samples {

  public static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

  private Samples() {}

  public static NewsArticle news(String slug, Audience audience, Instant publishedAt) {
    return news(slug, audience, publishedAt, PublicationStatus.PUBLISHED);
  }

  public static NewsArticle news(
      String slug, Audience audience, Instant publishedAt, PublicationStatus status) {
    return new NewsArticle(
        new ContentRef(slug),
        slug,
        ArticleKind.NEWS,
        Language.EN,
        Set.of(Language.EN),
        "title " + slug,
        null,
        "<p>" + slug + "</p>",
        null,
        null,
        audience,
        null,
        status,
        publishedAt,
        null);
  }

  public static HelpArticle help(String ref, Language lang, boolean retired) {
    return new HelpArticle(
        new ContentRef(ref),
        "help-" + ref,
        HelpKind.FAQ,
        null,
        null,
        lang,
        Set.of(lang),
        "t",
        "b",
        null,
        PublicationStatus.PUBLISHED,
        retired,
        T0);
  }
}
