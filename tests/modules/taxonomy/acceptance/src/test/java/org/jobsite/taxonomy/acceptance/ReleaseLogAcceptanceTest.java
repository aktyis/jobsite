package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.query.GetRelease;
import org.jobsite.taxonomy.application.query.ListReleases;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S4 — release log reads (GetRelease, ListReleases, release, releasesSince; AC-14). */
@Tag("BC-02")
class ReleaseLogAcceptanceTest {

  private final TaxonomyHarness tax = new TaxonomyHarness();

  @Test
  @DisplayName(
      "T-BC02-A11 AC-BC02-14 AC-BC02-06 releasesSince(TaxonomyVersion(2)) after releases 3 and 4 returns [3, 4] in order with their changes")
  void releasesSince() {
    tax.givenCurrentVersion(2);
    tax.givenReleaseWithSkill("R3");
    tax.givenReleaseWithSkill("R4");

    List<TaxonomyReleaseView> since = tax.reader.releasesSince(new TaxonomyVersion(2));

    assertThat(since).extracting(r -> r.version().value()).containsExactly(3L, 4L);
    assertThat(since.get(0).changes())
        .containsExactly(new TaxonomyChange(TaxonomyItemType.SKILL, "R3", ChangeType.ADDED));
    assertThat(since.get(1).changes())
        .containsExactly(new TaxonomyChange(TaxonomyItemType.SKILL, "R4", ChangeType.ADDED));
    assertThat(tax.reader.releasesSince(new TaxonomyVersion(4))).isEmpty();
  }

  @Test
  @DisplayName("AC-BC02-14 GetRelease returns the published release with its changes")
  void getRelease() {
    tax.givenCurrentVersion(2);

    TaxonomyReleaseView view = assertSuccess(tax.bus.ask(new GetRelease(new TaxonomyVersion(2))));

    assertThat(view.version()).isEqualTo(new TaxonomyVersion(2));
    assertThat(view.publishedAt()).isEqualTo(TaxonomyHarness.T0);
    assertThat(view.changes())
        .containsExactly(new TaxonomyChange(TaxonomyItemType.SKILL, "seed-2", ChangeType.ADDED));
  }

  @Test
  @DisplayName("AC-BC02-14 GetRelease of an unknown version fails TAXONOMY_RELEASE_NOT_FOUND")
  void getUnknownRelease() {
    tax.givenCurrentVersion(1);

    assertFailure(
        tax.bus.ask(new GetRelease(new TaxonomyVersion(7))), "TAXONOMY_RELEASE_NOT_FOUND");
    assertThat(tax.reader.release(new TaxonomyVersion(7))).isEmpty();
  }

  @Test
  @DisplayName("AC-BC02-14 ListReleases pages over all releases with the total count")
  void listReleases() {
    tax.givenCurrentVersion(3);

    Page<TaxonomyReleaseView> page = assertSuccess(tax.bus.ask(new ListReleases(0, 2)));

    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.page()).isZero();
    assertThat(page.size()).isEqualTo(2);
    assertThat(page.items()).hasSize(2);
    Page<TaxonomyReleaseView> second = assertSuccess(tax.bus.ask(new ListReleases(1, 2)));
    assertThat(second.items()).hasSize(1);
    assertThat(
            java.util.stream.Stream.concat(page.items().stream(), second.items().stream())
                .map(r -> r.version().value()))
        .containsExactlyInAnyOrder(1L, 2L, 3L);
  }
}
