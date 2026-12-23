package org.jobsite.content.application.query;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.port.ContentReader;
import org.jobsite.content.domain.service.ArticleUrlResolver;

/** FindArticleUrl: ArticleUrlResolver over the cached reader (help first, INV-13). */
public final class FindArticleUrlHandler
    implements NonTransactionalQueryHandler<FindArticleUrl, Optional<URI>> {

  private final ContentReader reader;
  private final URI publicBaseUrl;

  public FindArticleUrlHandler(ContentReader reader, URI publicBaseUrl) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.publicBaseUrl = Objects.requireNonNull(publicBaseUrl, "publicBaseUrl");
  }

  @Override
  public Class<FindArticleUrl> queryType() {
    return FindArticleUrl.class;
  }

  @Override
  public Result<Optional<URI>> handle(FindArticleUrl q) {
    if (q.lang() == null) {
      return Result.failure(ContentErrors.invalidQuery("lang is required"));
    }
    return Reads.guarded(() ->
        Result.success(ArticleUrlResolver.resolve(q.slug(), q.lang(), reader, publicBaseUrl)));
  }
}
