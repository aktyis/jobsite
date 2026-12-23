package org.jobsite.content.api;

import java.util.List;
import java.util.Locale;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.content.api.dto.HelpArticleResponse;
import org.jobsite.content.api.dto.HelpSummaryResponse;
import org.jobsite.content.api.dto.MediaResponse;
import org.jobsite.content.api.dto.NewsArticleResponse;
import org.jobsite.content.api.dto.PolicyPageResponse;
import org.jobsite.content.application.query.HelpArticleView;
import org.jobsite.content.application.query.HelpSummaryView;
import org.jobsite.content.application.query.MediaView;
import org.jobsite.content.application.query.NewsArticleView;
import org.jobsite.content.application.query.PolicyPageView;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.PolicyPageKey;

/**
 * Views to REST responses where a view carries a domain enum (arch review S-4). Every domain enum
 * is mapped to its wire value by an exhaustive switch, so renaming or adding a constant fails the
 * build instead of silently changing the public JSON.
 */
final class ContentApiMapper {

  private ContentApiMapper() {}

  static String wire(HelpKind kind) {
    return switch (kind) {
      case FAQ -> "FAQ";
      case HELP -> "HELP";
      case LAW_REGULATION -> "LAW_REGULATION";
      case CONTRACT_TYPE -> "CONTRACT_TYPE";
    };
  }

  /** The {@code kind} query parameter (case-insensitive); unknown is {@code null}. */
  static HelpKind helpKind(String value) {
    if (value == null) {
      return null;
    }
    return switch (value.strip().toUpperCase(Locale.ROOT)) {
      case "FAQ" -> HelpKind.FAQ;
      case "HELP" -> HelpKind.HELP;
      case "LAW_REGULATION" -> HelpKind.LAW_REGULATION;
      case "CONTRACT_TYPE" -> HelpKind.CONTRACT_TYPE;
      default -> null;
    };
  }

  static String wire(MediaType type) {
    return switch (type) {
      case IMAGE -> "IMAGE";
      case VIDEO -> "VIDEO";
      case EMBED -> "EMBED";
      case PLACEHOLDER -> "PLACEHOLDER";
    };
  }

  static String wire(PolicyPageKey key) {
    return switch (key) {
      case PRIVACY_POLICY -> "PRIVACY_POLICY";
      case COOKIE_POLICY -> "COOKIE_POLICY";
    };
  }

  /** The kebab-case path key of a policy page; unknown is {@code null}. */
  static PolicyPageKey policyPageKey(String path) {
    return switch (path) {
      case "privacy-policy" -> PolicyPageKey.PRIVACY_POLICY;
      case "cookie-policy" -> PolicyPageKey.COOKIE_POLICY;
      default -> null;
    };
  }

  static List<MediaResponse> media(List<MediaView> media) {
    return media.stream()
        .map(m ->
            new MediaResponse(
                wire(m.type()), m.url(), m.altText(), m.captionsUrl(), m.transcript()))
        .toList();
  }

  static NewsArticleResponse newsArticle(NewsArticleView v) {
    return new NewsArticleResponse(
        v.ref(),
        v.slug(),
        v.kind(),
        v.language(),
        v.availableLanguages(),
        v.title(),
        v.summary(),
        v.bodyHtml(),
        v.categories(),
        v.tags(),
        media(v.media()),
        v.publishedAt(),
        v.updatedAt());
  }

  static HelpArticleResponse helpArticle(HelpArticleView v) {
    return new HelpArticleResponse(
        v.ref(),
        v.slug(),
        wire(v.kind()),
        v.topic(),
        v.language(),
        v.availableLanguages(),
        v.title(),
        v.bodyHtml(),
        media(v.media()),
        v.lastUpdatedAt());
  }

  static HelpSummaryResponse helpSummary(HelpSummaryView v) {
    return new HelpSummaryResponse(
        v.ref(), v.slug(), wire(v.kind()), v.title(), v.topic(), v.language(), v.lastUpdatedAt());
  }

  static Page<HelpSummaryResponse> helpPage(Page<HelpSummaryView> page) {
    return new Page<>(
        page.items().stream().map(ContentApiMapper::helpSummary).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static PolicyPageResponse policyPage(PolicyPageView v) {
    return new PolicyPageResponse(
        wire(v.key()), v.language(), v.title(), v.bodyHtml(), v.lastUpdatedAt());
  }
}
