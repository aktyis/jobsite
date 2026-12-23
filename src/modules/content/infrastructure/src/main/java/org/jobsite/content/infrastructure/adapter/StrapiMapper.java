package org.jobsite.content.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.jobsite.content.domain.model.TourStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Maps Strapi v4 REST entries ({@code {id, attributes}}) to the read models (Q-BC06-PL-16, trace
 * TS-13). ContentRef = the canonical id: the smallest id among the entry and its {@code
 * localizations} (P3-BC06-T-REF). {@code publishedAt = null} = DRAFT. An entry that cannot be
 * mapped (unknown enum, invalid job posting id) is skipped with a WARN.
 */
final class StrapiMapper {

  private static final Logger LOG = LoggerFactory.getLogger(StrapiMapper.class);

  private StrapiMapper() {}

  // ------------------------------------------------------------------ common

  static JsonNode attrs(JsonNode entry) {
    return entry.path("attributes");
  }

  static long id(JsonNode entry) {
    return entry.path("id").asLong();
  }

  static List<JsonNode> localizations(JsonNode entry) {
    JsonNode loc = attrs(entry).path("localizations");
    JsonNode data = loc.has("data") ? loc.path("data") : loc;
    List<JsonNode> out = new ArrayList<>();
    if (data.isArray()) {
      data.forEach(out::add);
    }
    return out;
  }

  static ContentRef canonicalRef(JsonNode entry) {
    long min = id(entry);
    for (JsonNode l : localizations(entry)) {
      long other = l.path("id").asLong(Long.MAX_VALUE);
      if (other > 0 && other < min) {
        min = other;
      }
    }
    return new ContentRef(Long.toString(min));
  }

  static Optional<Language> language(String locale) {
    if (locale == null || locale.isBlank()) {
      return Optional.empty();
    }
    int cut = locale.indexOf('-') >= 0 ? locale.indexOf('-') : locale.indexOf('_');
    String primary = cut < 0 ? locale : locale.substring(0, cut);
    return Language.of(primary).fold(Optional::of, e -> Optional.empty());
  }

  static Optional<Language> localeOf(JsonNode entry) {
    return language(text(attrs(entry), "locale"));
  }

  /** The language of a localization reference. */
  static Optional<Language> localeOfLocalization(JsonNode localization) {
    JsonNode a = localization.path("attributes");
    String locale = a.isMissingNode() ? text(localization, "locale") : text(a, "locale");
    return language(locale);
  }

  static Set<Language> available(JsonNode entry, Language own) {
    Set<Language> out = EnumSet.of(own);
    for (JsonNode l : localizations(entry)) {
      localeOfLocalization(l).ifPresent(out::add);
    }
    return out;
  }

  static String text(JsonNode node, String field) {
    JsonNode v = node.path(field);
    return v.isMissingNode() || v.isNull() ? null : v.asText();
  }

  static Instant instant(JsonNode node, String field) {
    String v = text(node, field);
    if (v == null || v.isBlank()) {
      return null;
    }
    try {
      return Instant.parse(v);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** {@code true} (and a WARN) when a required string attribute is absent or blank (S-7). */
  static boolean missing(JsonNode entry, String type, JsonNode a, String... required) {
    for (String field : required) {
      String v = text(a, field);
      if (v == null || v.isBlank()) {
        LOG.warn(
            "CMS {} entry {} skipped: required attribute {} is missing", type, id(entry), field);
        return true;
      }
    }
    return false;
  }

  static PublicationStatus status(JsonNode a) {
    return instant(a, "publishedAt") == null
        ? PublicationStatus.DRAFT
        : PublicationStatus.PUBLISHED;
  }

  static List<String> strings(JsonNode node, String field) {
    List<String> out = new ArrayList<>();
    JsonNode v = node.path(field);
    if (v.isArray()) {
      v.forEach(x -> {
        if (!x.isNull()) {
          out.add(x.asText());
        }
      });
    }
    return out;
  }

  static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  static Set<AudienceRole> roles(JsonNode a) {
    Set<AudienceRole> out = EnumSet.noneOf(AudienceRole.class);
    for (String r : strings(a, "audienceRoles")) {
      AudienceRole role = enumValue(AudienceRole.class, r);
      if (role != null) {
        out.add(role);
      }
    }
    return out;
  }

  static URI uri(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return new URI(value.strip());
    } catch (java.net.URISyntaxException e) {
      return null;
    }
  }

  static List<MediaItem> media(JsonNode a) {
    List<MediaItem> out = new ArrayList<>();
    JsonNode v = a.path("media");
    JsonNode list = v.has("data") ? v.path("data") : v;
    if (list.isArray()) {
      for (JsonNode m : list) {
        JsonNode n = m.has("attributes") ? m.path("attributes") : m;
        MediaType type = enumValue(MediaType.class, text(n, "type"));
        if (type == null) {
          continue;
        }
        out.add(
            new MediaItem(
                type,
                uri(text(n, "url")),
                text(n, "altText"),
                uri(text(n, "captionsUrl")),
                text(n, "transcript")));
      }
    }
    return out;
  }

  // ------------------------------------------------------------------ types

  static Optional<NewsArticle> news(JsonNode entry) {
    JsonNode a = attrs(entry);
    Optional<Language> lang = localeOf(entry);
    ArticleKind kind = enumValue(ArticleKind.class, text(a, "kind"));
    if (lang.isEmpty() || kind == null) {
      LOG.warn("CMS news entry {} skipped: unknown locale or kind", id(entry));
      return Optional.empty();
    }
    if (missing(entry, "news", a, "slug", "title")) {
      return Optional.empty();
    }
    Instant published = instant(a, "publishedAt");
    return Optional.of(
        new NewsArticle(
            canonicalRef(entry),
            text(a, "slug"),
            kind,
            lang.get(),
            available(entry, lang.get()),
            text(a, "title"),
            text(a, "summary"),
            text(a, "body"),
            strings(a, "categories"),
            strings(a, "tags"),
            new Audience(
                roles(a),
                Set.copyOf(strings(a, "sectorCodes")),
                Set.copyOf(strings(a, "governorateCodes"))),
            media(a),
            status(a),
            published,
            instant(a, "updatedAt")));
  }

  static Optional<HelpArticle> help(JsonNode entry) {
    JsonNode a = attrs(entry);
    Optional<Language> lang = localeOf(entry);
    HelpKind kind = enumValue(HelpKind.class, text(a, "kind"));
    if (lang.isEmpty() || kind == null) {
      LOG.warn("CMS help entry {} skipped: unknown locale or kind", id(entry));
      return Optional.empty();
    }
    if (missing(entry, "help", a, "slug", "title")) {
      return Optional.empty();
    }
    Instant updated = instant(a, "updatedAt");
    if (updated == null) {
      updated = instant(a, "publishedAt");
    }
    if (updated == null) {
      updated = instant(a, "createdAt");
    }
    if (updated == null) {
      updated = Instant.EPOCH;
    }
    return Optional.of(
        new HelpArticle(
            canonicalRef(entry),
            text(a, "slug"),
            kind,
            text(a, "topic"),
            roles(a),
            lang.get(),
            available(entry, lang.get()),
            text(a, "title"),
            text(a, "body"),
            media(a),
            status(a),
            a.path("retired").asBoolean(false),
            updated));
  }

  static Optional<ContextHelp> contextHelp(JsonNode entry) {
    JsonNode a = attrs(entry);
    Optional<Language> lang = localeOf(entry);
    if (lang.isEmpty()
        || status(a) != PublicationStatus.PUBLISHED
        || missing(entry, "context help", a, "pageKey", "title")) {
      return Optional.empty();
    }
    String field = text(a, "fieldKey");
    return Optional.of(
        new ContextHelp(
            text(a, "pageKey"),
            field == null || field.isBlank() ? null : field,
            lang.get(),
            text(a, "title"),
            text(a, "body"),
            ContentRef.parse(text(a, "helpArticleRef")).orElse(null)));
  }

  static Optional<GuidedTour> tour(JsonNode entry) {
    JsonNode a = attrs(entry);
    Optional<Language> lang = localeOf(entry);
    AudienceRole role = enumValue(AudienceRole.class, text(a, "role"));
    if (lang.isEmpty()
        || role == null
        || status(a) != PublicationStatus.PUBLISHED
        || missing(entry, "guided tour", a, "tourKey")) {
      return Optional.empty();
    }
    List<TourStep> steps = new ArrayList<>();
    JsonNode s = a.path("steps");
    if (s.isArray()) {
      s.forEach(step ->
          steps.add(
              new TourStep(
                  step.path("order").asInt(),
                  text(step, "targetKey"),
                  text(step, "title"),
                  text(step, "body"))));
    }
    return Optional.of(new GuidedTour(text(a, "tourKey"), role, lang.get(), steps));
  }

  static Optional<PolicyPage> policyPage(JsonNode entry) {
    JsonNode a = attrs(entry);
    Optional<Language> lang = localeOf(entry);
    PolicyPageKey key = enumValue(PolicyPageKey.class, text(a, "key"));
    if (lang.isEmpty()
        || key == null
        || status(a) != PublicationStatus.PUBLISHED
        || missing(entry, "policy page", a, "title")) {
      return Optional.empty();
    }
    Instant updated = instant(a, "updatedAt");
    return Optional.of(
        new PolicyPage(
            key,
            lang.get(),
            text(a, "title"),
            text(a, "body"),
            updated == null ? instant(a, "publishedAt") : updated));
  }

  static Optional<FeaturedJobPick> pick(JsonNode entry) {
    JsonNode a = attrs(entry);
    var job = JobPostingId.of(text(a, "jobPostingId"));
    if (job.isFailure()) {
      LOG.warn("CMS featured pick {} skipped: jobPostingId is not a UUID", id(entry));
      return Optional.empty();
    }
    return Optional.of(
        new FeaturedJobPick(
            new ContentRef(Long.toString(id(entry))),
            job.value(),
            a.path("displayOrder").asInt(0),
            instant(a, "featuredFrom"),
            instant(a, "featuredUntil"),
            status(a)));
  }
}
