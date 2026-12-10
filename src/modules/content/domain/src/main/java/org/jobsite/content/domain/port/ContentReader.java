package org.jobsite.content.domain.port;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.PolicyPageKey;

/**
 * Outbound ACL to the external headless CMS (package §5.1, TD §15). Results carry their CMS status
 * and retired flag; the application re-applies visibility (INV-01). An unreachable CMS is any
 * unchecked exception. Exact-language lookups: a missing version is absent (the application applies
 * the language fallback).
 */
public interface ContentReader {

  ContentPage<NewsArticle> searchNews(NewsSearchCriteria criteria);

  Optional<NewsArticle> findNews(ContentRef ref, Language language);

  Optional<NewsArticle> findNewsBySlug(String slug, Language language);

  List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit);

  List<NewsArticle> newsForAudience(Audience audience, Language language, int limit);

  ContentPage<HelpArticle> searchHelp(HelpSearchCriteria criteria);

  Optional<HelpArticle> findHelp(ContentRef ref, Language language);

  Optional<HelpArticle> findHelpBySlug(String slug, Language language);

  Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language);

  List<GuidedTour> guidedTours(AudienceRole role, Language language);

  Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language);

  /** All picks incl. unpublished; FeaturedJobsPolicy filters. */
  List<FeaturedJobPick> featuredJobPicks();
}
