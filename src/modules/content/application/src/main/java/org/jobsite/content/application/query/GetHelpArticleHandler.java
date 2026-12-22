package org.jobsite.content.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.policy.ContentVisibilityPolicy;
import org.jobsite.content.domain.policy.LanguageFallbackPolicy;
import org.jobsite.content.domain.port.ContentReader;

/**
 * GetHelpArticle: slug first, then ref (Q-BC06-PL-09), each with language fallback; retired or
 * draft is {@code CONTENT_NOT_FOUND} (INV-01).
 */
public final class GetHelpArticleHandler
    implements NonTransactionalQueryHandler<GetHelpArticle, HelpArticleView> {

  private final ContentReader reader;
  private final ContentViews views;

  public GetHelpArticleHandler(ContentReader reader, ContentViews views) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.views = Objects.requireNonNull(views, "views");
  }

  @Override
  public Class<GetHelpArticle> queryType() {
    return GetHelpArticle.class;
  }

  @Override
  public Result<HelpArticleView> handle(GetHelpArticle q) {
    if (q.lang() == null) {
      return Result.failure(ContentErrors.invalidQuery("lang is required"));
    }
    if (q.refOrSlug() == null || q.refOrSlug().isBlank()) {
      return Result.failure(ContentErrors.notFound());
    }
    return Reads.guarded(() -> {
      for (Language l : LanguageFallbackPolicy.order(q.lang())) {
        Optional<HelpArticle> bySlug =
            reader.findHelpBySlug(q.refOrSlug(), l).filter(ContentVisibilityPolicy::isVisible);
        if (bySlug.isPresent()) {
          return Result.success(views.help(bySlug.get()));
        }
      }
      Optional<ContentRef> ref = ContentRef.parse(q.refOrSlug());
      if (ref.isPresent()) {
        for (Language l : LanguageFallbackPolicy.order(q.lang())) {
          Optional<HelpArticle> byRef =
              reader.findHelp(ref.get(), l).filter(ContentVisibilityPolicy::isVisible);
          if (byRef.isPresent()) {
            return Result.success(views.help(byRef.get()));
          }
        }
      }
      return Result.failure(ContentErrors.notFound());
    });
  }
}
