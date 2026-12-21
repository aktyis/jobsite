package org.jobsite.content.domain.service;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Test access to the package-private URL builder. */
public final class ArticleUrlResolverAccess {

  private ArticleUrlResolverAccess() {}

  public static URI url(URI base, Language language, String type, String slug) {
    return ArticleUrlResolver.url(base, language, type, slug);
  }
}
