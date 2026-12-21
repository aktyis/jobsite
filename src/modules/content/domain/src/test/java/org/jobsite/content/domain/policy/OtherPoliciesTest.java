package org.jobsite.content.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Visibility, language fallback, accessible media and featured jobs. */
@Tag("BC-06")
class OtherPoliciesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

  @Test
  void onlyPublishedAndNotRetiredIsVisible() {
    assertThat(ContentVisibilityPolicy.isVisible(PublicationStatus.PUBLISHED, false)).isTrue();
    assertThat(ContentVisibilityPolicy.isVisible(PublicationStatus.PUBLISHED, true)).isFalse();
    assertThat(ContentVisibilityPolicy.isVisible(PublicationStatus.DRAFT, false)).isFalse();
    assertThat(ContentVisibilityPolicy.isVisible((HelpArticle) null)).isFalse();
    assertThat(ContentVisibilityPolicy.isVisible(help(PublicationStatus.PUBLISHED, true)))
        .isFalse();
    assertThat(ContentVisibilityPolicy.isVisible(help(PublicationStatus.PUBLISHED, false)))
        .isTrue();
  }

  static HelpArticle help(PublicationStatus status, boolean retired) {
    return new HelpArticle(
        new ContentRef("1"),
        "s",
        HelpKind.FAQ,
        null,
        null,
        Language.EN,
        null,
        "t",
        "b",
        null,
        status,
        retired,
        NOW);
  }

  @Test
  void languageFallbackPrefersRequestedThenOther() {
    assertThat(LanguageFallbackPolicy.order(Language.EN)).containsExactly(Language.EN, Language.AR);
    assertThat(LanguageFallbackPolicy.order(Language.AR)).containsExactly(Language.AR, Language.EN);
    assertThat(LanguageFallbackPolicy.choose(Language.EN, Set.of(Language.AR)))
        .isEqualTo(Language.AR);
    assertThat(LanguageFallbackPolicy.choose(Language.EN, Set.of(Language.AR, Language.EN)))
        .isEqualTo(Language.EN);
    assertThat(LanguageFallbackPolicy.choose(Language.AR, Set.of())).isEqualTo(Language.AR);
    assertThat(LanguageFallbackPolicy.choose(Language.AR, null)).isEqualTo(Language.AR);
  }

  @Test
  void accessibleMediaFiltersAndReplaces() {
    AccessibleMediaPolicy policy = new AccessibleMediaPolicy(Set.of("www.youtube.com"));
    URI https = URI.create("https://cdn.example/a.mp4");
    List<MediaItem> out =
        policy.filter(
            List.of(
                new MediaItem(
                    MediaType.IMAGE, URI.create("https://cdn.example/a.png"), "a", null, null),
                new MediaItem(MediaType.IMAGE, URI.create("javascript:alert(1)"), "b", null, null),
                new MediaItem(MediaType.IMAGE, null, "c", null, null),
                new MediaItem(
                    MediaType.EMBED,
                    URI.create("https://www.youtube.com/embed/x"),
                    "d",
                    null,
                    null),
                new MediaItem(
                    MediaType.EMBED, URI.create("https://evil.example/embed/x"), "e", null, null),
                new MediaItem(
                    MediaType.VIDEO, https, "f", URI.create("https://cdn.example/f.vtt"), null),
                new MediaItem(MediaType.VIDEO, https, "g", null, "transcript"),
                new MediaItem(MediaType.VIDEO, https, "h", null, " "),
                new MediaItem(MediaType.VIDEO, URI.create("ftp://cdn.example/x"), "i", null, "t"),
                new MediaItem(MediaType.PLACEHOLDER, https, "j", null, null)));

    assertThat(out).extracting(MediaItem::altText).containsExactly("a", "d", "f", "g", "h", "j");
    assertThat(out.get(4).type()).isEqualTo(MediaType.PLACEHOLDER);
    assertThat(out.get(4).url()).isNull();
    assertThat(out.get(5).url()).isNull();
    assertThat(out.get(2).type()).isEqualTo(MediaType.VIDEO);
    assertThat(policy.filter(null)).isEmpty();
  }

  private static FeaturedJobPick pick(
      String uuid, int order, Instant from, Instant until, PublicationStatus status) {
    return new FeaturedJobPick(
        new ContentRef("p" + order),
        new JobPostingId(UUID.fromString(uuid)),
        order,
        from,
        until,
        status);
  }

  private static final String A = "00000000-0000-4000-b000-00000000000a";
  private static final String B = "00000000-0000-4000-b000-00000000000b";
  private static final String C = "00000000-0000-4000-b000-00000000000c";
  private static final String D = "00000000-0000-4000-b000-00000000000d";

  @Test
  void featuredJobsVisibleInWindowOrderedDedupedLimited() {
    List<FeaturedJobPick> picks =
        List.of(
            pick(A, 2, null, null, PublicationStatus.PUBLISHED),
            pick(B, 1, NOW, NOW.plusSeconds(60), PublicationStatus.PUBLISHED),
            pick(C, 0, NOW.plusSeconds(1), null, PublicationStatus.PUBLISHED),
            pick(D, 0, null, NOW, PublicationStatus.PUBLISHED),
            pick(D, 0, null, null, PublicationStatus.DRAFT),
            pick(A, 3, null, null, PublicationStatus.PUBLISHED));

    assertThat(FeaturedJobsPolicy.select(picks, NOW, 20))
        .extracting(JobPostingId::value)
        .containsExactly(UUID.fromString(B), UUID.fromString(A));
    assertThat(FeaturedJobsPolicy.select(picks, NOW, 1)).hasSize(1);
    assertThat(FeaturedJobsPolicy.select(picks, NOW, 0)).isEmpty();
  }

  @Test
  void featuredFromBreaksDisplayOrderTiesNullsFirst() {
    List<FeaturedJobPick> picks =
        List.of(
            pick(A, 1, NOW.minusSeconds(10), null, PublicationStatus.PUBLISHED),
            pick(B, 1, null, null, PublicationStatus.PUBLISHED),
            pick(C, 1, NOW.minusSeconds(20), null, PublicationStatus.PUBLISHED));

    assertThat(FeaturedJobsPolicy.select(picks, NOW, 5))
        .extracting(JobPostingId::value)
        .containsExactly(UUID.fromString(B), UUID.fromString(C), UUID.fromString(A));
  }
}
