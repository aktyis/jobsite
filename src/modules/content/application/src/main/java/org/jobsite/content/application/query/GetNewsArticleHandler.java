package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/** GetNewsArticle: visible version in the requested language, else the other (INV-01, -02). */
public final class GetNewsArticleHandler
    implements NonTransactionalQueryHandler<GetNewsArticle, NewsArticleView> {

  private final ContentReader reader;
  private final ContentViews views;

  public GetNewsArticleHandler(ContentReader reader, ContentViews views) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetNewsArticle> queryType() {
    return GetNewsArticle.class;
  }

  @Override
  public Result<NewsArticleView> handle(GetNewsArticle q) {
    if (q.lang() == null) {
      return Result.failure(ContentErrors.invalidQuery("lang is required"));
    }
    if (q.slug() == null || q.slug().isBlank()) {
      return Result.failure(ContentErrors.notFound());
    }
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(q.lang())) {
        Optional<NewsArticle> a =
            reader.findNewsBySlug(q.slug(), l).filter(ContentVisibilityPolicy::isVisible);
        if (a.isPresent()) {
          return Result.success(views.news(a.get()));
        }
      }
      return Result.failure(ContentErrors.notFound());
    });
  }
}
