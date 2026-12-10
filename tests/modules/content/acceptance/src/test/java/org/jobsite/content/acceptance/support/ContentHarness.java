package org.jobsite.content.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.content.application.ContentApplicationModule;
import org.jobsite.content.application.ContentDependencies;
import org.jobsite.content.application.ContentSettings;
import org.jobsite.content.application.command.SubmitHelpFeedbackCommand;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.content.contracts.api.NewsSummaryView;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.infrastructure.adapter.OwaspRichTextSanitizer;

/**
 * BC-06 assembled for acceptance tests as Foundations §5.6 / §10.3 and slice plan rule 11
 * prescribe: {@code ContentApplicationModule.handlers(new ContentDependencies(...))} on an {@link
 * InMemoryBus}; the CMS port replaced by {@link InMemoryContentReader} seeded with {@link
 * ContentFixtures}; {@link InMemoryHelpFeedbackRepository}; {@link InMemoryContentCache}; the real
 * {@link OwaspRichTextSanitizer} (pure); {@link MutableClock} at {@link ContentFixtures#T0}; {@link
 * SequentialIdGenerator}. Other modules' view of BC-06 is {@link ContentQueries} built over the
 * same bus (K-47 provider rule, plan rule 3).
 */
public final class ContentHarness {

  /** Package defaults (slice plan rule 7). */
  public static final Duration TTL = Duration.ofSeconds(60);

  public static final Duration MAX_STALE = Duration.ofHours(24);
  public static final int FEATURED_MAX = 20;

  public static final Actor JOB_SEEKER =
      TestActors.jobSeeker(account("00000000-0000-4000-a000-000000005e01"));
  public static final Actor EMPLOYER_OWNER =
      TestActors.employerOwner(account("00000000-0000-4000-a000-00000000e001"));
  public static final Actor EMPLOYER_RECRUITER =
      TestActors.employerRecruiter(account("00000000-0000-4000-a000-00000000e002"));
  public static final Actor CONTENT_EDITOR = TestActors.contentEditor(true);
  public static final Actor CONTENT_EDITOR_NO_MFA = TestActors.contentEditor(false);
  public static final Actor ADMIN = TestActors.admin(true);
  public static final Actor GUEST = TestActors.guest();

  public final MutableClock clock = new MutableClock(ContentFixtures.T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final InMemoryContentReader cms = new InMemoryContentReader();
  public final InMemoryHelpFeedbackRepository feedback = new InMemoryHelpFeedbackRepository();
  public final InMemoryContentCache cache = new InMemoryContentCache();
  public final OwaspRichTextSanitizer sanitizer =
      new OwaspRichTextSanitizer(ContentFixtures.EMBED_HOSTS);
  public final ContentSettings settings =
      new ContentSettings(
          ContentFixtures.PUBLIC_BASE_URL,
          TTL,
          MAX_STALE,
          FEATURED_MAX,
          ContentFixtures.EMBED_HOSTS);

  public final ContentDependencies deps =
      new ContentDependencies(cms, feedback, cache, sanitizer, settings, clock, ids);

  public final InMemoryBus bus = InMemoryBus.of(ContentApplicationModule.handlers(deps));
  public final ContentQueries queries = ContentApplicationModule.contentQueries(bus);

  /** Harness with the full §13.2 data set. */
  public ContentHarness() {
    this(true);
  }

  /** Harness with ({@code true}) or without the §13.2 data set. */
  public ContentHarness(boolean seed) {
    if (seed) {
      ContentFixtures.seed(cms);
    }
  }

  // ------------------------------------------------------------------ helpers

  public List<NewsSummaryView> latestEn(int limit) {
    return ResultAssertions.assertSuccess(bus.ask(new GetLatestNews(null, Language.EN, limit)));
  }

  public Result<HelpFeedbackId> submit(String ref, boolean helpful, String comment, Language lang) {
    return bus.send(new SubmitHelpFeedbackCommand(ref, helpful, comment, lang));
  }

  /** Submits feedback and asserts success (seed step). */
  public HelpFeedbackId givenFeedback(String ref, boolean helpful, String comment) {
    Result<HelpFeedbackId> r = submit(ref, helpful, comment, comment == null ? null : Language.EN);
    assertThat(r.isSuccess())
        .as("seed: feedback %s -> %s", ref, ResultAssertions.describe(r))
        .isTrue();
    return r.value();
  }

  public static UserAccountId account(String uuid) {
    return new UserAccountId(UUID.fromString(uuid));
  }

  public static List<String> slugs(List<NewsSummaryView> items) {
    return items.stream().map(NewsSummaryView::slug).toList();
  }
}
