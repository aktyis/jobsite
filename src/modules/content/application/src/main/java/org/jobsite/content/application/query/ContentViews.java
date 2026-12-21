package org.jobsite.content.application.query;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.TourStep;
import org.jobsite.content.domain.policy.AccessibleMediaPolicy;
import org.jobsite.content.domain.port.RichTextSanitizer;

/**
 * The read pipeline after visibility and language fallback (plan rule 4): bodies through the {@link
 * RichTextSanitizer} (INV-06), media through the {@link AccessibleMediaPolicy} (INV-05), then
 * mapping to views. Domain enums map to the contract enums by name (parity is unit-tested).
 *
 * <p>Rich text fields ({@code bodyHtml}, context help {@code body}, tour step {@code body}) are
 * sanitized HTML. Every other CMS string (titles, summaries, categories, tags, alt text,
 * transcripts) is <b>plain text</b>: clients must render it as text, never as HTML (code review
 * S-2). Media URLs, including caption URLs, are http(s) only.
 */
public final class ContentViews {

  private static final Logger LOG = System.getLogger(ContentViews.class.getName());

  /** Newest first; unknown publication times last. */
  public static final Comparator<NewsArticle> NEWEST_FIRST =
      Comparator.comparing(
          NewsArticle::publishedAt, Comparator.nullsLast(Comparator.<Instant>reverseOrder()));

  private final RichTextSanitizer sanitizer;
  private final AccessibleMediaPolicy media;

  public ContentViews(RichTextSanitizer sanitizer, AccessibleMediaPolicy media) {
    this.sanitizer = Objects.requireNonNull(sanitizer, "sanitizer");
    this.media = Objects.requireNonNull(media, "media");
  }

  NewsArticleView news(NewsArticle a) {
    return new NewsArticleView(
        a.ref().value(),
        a.slug(),
        contract(a.kind()),
        a.language(),
        a.availableLanguages(),
        a.title(),
        a.summary(),
        sanitizer.sanitize(a.bodyHtml()),
        a.categories(),
        a.tags(),
        media(a.ref(), a.media()),
        a.publishedAt(),
        a.updatedAt());
  }

  HelpArticleView help(HelpArticle a) {
    return new HelpArticleView(
        a.ref().value(),
        a.slug(),
        a.kind(),
        a.topic(),
        a.language(),
        a.availableLanguages(),
        a.title(),
        sanitizer.sanitize(a.bodyHtml()),
        media(a.ref(), a.media()),
        a.lastUpdatedAt());
  }

  ContextHelpView contextHelp(ContextHelp h) {
    return new ContextHelpView(
        h.pageKey(),
        h.fieldKey(),
        h.language(),
        h.title(),
        sanitizer.sanitize(h.body()),
        h.helpArticleRef() == null ? null : h.helpArticleRef().value());
  }

  PolicyPageView policyPage(PolicyPage p) {
    return new PolicyPageView(
        p.key(), p.language(), p.title(), sanitizer.sanitize(p.bodyHtml()), p.lastUpdatedAt());
  }

  private List<MediaView> media(ContentRef ref, List<MediaItem> items) {
    List<MediaItem> filtered = media.filter(items);
    if (filtered.stream().anyMatch(m -> m.type() == MediaType.PLACEHOLDER)) {
      LOG.log(Level.WARNING, "CONTENT_MEDIA_INACCESSIBLE ref={0}", ref.value());
    }
    return filtered.stream()
        .map(m -> new MediaView(m.type(), m.url(), m.altText(), m.captionsUrl(), m.transcript()))
        .toList();
  }

  static NewsSummaryView summary(NewsArticle a) {
    return new NewsSummaryView(
        a.ref().value(),
        a.slug(),
        contract(a.kind()),
        a.language(),
        a.title(),
        a.summary(),
        a.categories(),
        a.tags(),
        a.publishedAt());
  }

  static HelpSummaryView helpSummary(HelpArticle a) {
    return new HelpSummaryView(
        a.ref().value(), a.slug(), a.kind(), a.title(), a.topic(), a.language(), a.lastUpdatedAt());
  }

  GuidedTourView tour(GuidedTour t) {
    return new GuidedTourView(
        t.tourKey(),
        contract(t.role()),
        t.language(),
        t.steps().stream()
            .sorted(Comparator.comparingInt(TourStep::order))
            .map(s ->
                new TourStepView(s.order(), s.targetKey(), s.title(), sanitizer.sanitize(s.body())))
            .toList());
  }

  static org.jobsite.content.contracts.api.ArticleKind contract(ArticleKind kind) {
    return kind == null ? null : org.jobsite.content.contracts.api.ArticleKind.valueOf(kind.name());
  }

  static ArticleKind domain(org.jobsite.content.contracts.api.ArticleKind kind) {
    return kind == null ? null : ArticleKind.valueOf(kind.name());
  }

  static org.jobsite.content.contracts.api.AudienceRole contract(AudienceRole role) {
    return role == null
        ? null
        : org.jobsite.content.contracts.api.AudienceRole.valueOf(role.name());
  }

  static AudienceRole domain(org.jobsite.content.contracts.api.AudienceRole role) {
    return role == null ? null : AudienceRole.valueOf(role.name());
  }
}
