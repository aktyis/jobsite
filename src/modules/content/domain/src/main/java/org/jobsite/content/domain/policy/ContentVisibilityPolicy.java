package org.jobsite.content.domain.policy;

import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;

/** INV-01: only PUBLISHED and (for help) non-retired content is served. */
public final class ContentVisibilityPolicy {

  private ContentVisibilityPolicy() {}

  public static boolean isVisible(PublicationStatus status, boolean retired) {
    return status == PublicationStatus.PUBLISHED && !retired;
  }

  public static boolean isVisible(NewsArticle article) {
    return article != null && isVisible(article.status(), false);
  }

  public static boolean isVisible(HelpArticle article) {
    return article != null && isVisible(article.status(), article.retired());
  }

  public static boolean isVisible(FeaturedJobPick pick) {
    return pick != null && isVisible(pick.status(), false);
  }
}
