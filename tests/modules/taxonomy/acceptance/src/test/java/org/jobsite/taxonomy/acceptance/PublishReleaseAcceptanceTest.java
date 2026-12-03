package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.JOB_SEEKER;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.T0;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.PublishTaxonomyReleaseCommand;
import org.jobsite.taxonomy.application.command.WithdrawProposalCommand;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — PublishTaxonomyRelease and TaxonomyAdministration.publishRelease → TaxonomyUpdated #36
 * (BC-02 §14.1 worked slice; INV-08, 09, 13; AC-05, 06, 07, 15).
 */
@Tag("BC-02")
class PublishReleaseAcceptanceTest {

  private final TaxonomyHarness tax = new TaxonomyHarness();

  /** Current version 3 and an open change set with two proposals: add S-NEW, rename seed-3. */
  private void givenVersion3WithTwoProposals() {
    tax.givenCurrentVersion(3);
    tax.givenProposedSkill("S-NEW", "تصميم", "Design");
    assertSuccess(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.SKILL, "seed-3", "مهارة جديدة", "Renamed skill", ADMIN)));
    tax.events.clear();
  }

  @Test
  @DisplayName(
      "T-BC02-A02 AC-BC02-05 AC-BC02-06 AC-BC02-15 publishing 2 proposals at version 3 creates release 4, applies them and records one TaxonomyUpdated")
  void publishCreatesNextRelease() {
    givenVersion3WithTwoProposals();

    TaxonomyVersion version = assertSuccess(tax.publish());

    assertThat(version).isEqualTo(new TaxonomyVersion(4));
    List<TaxonomyChange> expected =
        List.of(
            new TaxonomyChange(TaxonomyItemType.SKILL, "S-NEW", ChangeType.ADDED),
            new TaxonomyChange(TaxonomyItemType.SKILL, "seed-3", ChangeType.RENAMED));
    assertThat(tax.events.events())
        .singleElement()
        .isInstanceOfSatisfying(
            TaxonomyUpdated.class,
            e -> {
              assertThat(e.taxonomyVersion()).isEqualTo(new TaxonomyVersion(4));
              assertThat(e.changes()).containsExactlyElementsOf(expected);
              assertThat(e.aggregateId()).isEqualTo("taxonomy");
            });
    SkillView added = tax.reader.findSkill(skill("S-NEW")).orElseThrow();
    assertThat(added.labelEn()).isEqualTo("Design");
    assertThat(added.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
    assertThat(added.lastChangedInVersion()).isEqualTo(new TaxonomyVersion(4));
    SkillView renamed = tax.reader.findSkill(skill("seed-3")).orElseThrow();
    assertThat(renamed.labelAr()).isEqualTo("مهارة جديدة");
    assertThat(renamed.labelEn()).isEqualTo("Renamed skill");
    assertThat(renamed.lastChangedInVersion()).isEqualTo(new TaxonomyVersion(4));
    assertThat(tax.reader.currentVersion()).isEqualTo(new TaxonomyVersion(4));
    TaxonomyReleaseView release = tax.reader.release(new TaxonomyVersion(4)).orElseThrow();
    assertThat(release.changes()).containsExactlyElementsOf(expected);
    assertThat(tax.changeSets.findOpen()).isEmpty();
    assertThat(tax.changeSets.all())
        .last()
        .extracting(TaxonomyChangeSet::status)
        .isEqualTo(ChangeSetStatus.PUBLISHED);
  }

  @Test
  @DisplayName(
      "AC-BC02-07 a release records who published it and when (publishedBy = actor, publishedAt = clock)")
  void releaseIsAudited() {
    tax.givenProposedSkill("S1", "لحام", "Welding");
    tax.clock.advance(Duration.ofMinutes(42));

    TaxonomyVersion version = assertSuccess(tax.publish());

    TaxonomyRelease release = tax.releases.findByVersion(version).orElseThrow();
    assertThat(release.publishedBy()).isEqualTo(ADMIN.userAccountId());
    assertThat(release.publishedAt()).isEqualTo(T0.plus(Duration.ofMinutes(42)));
    assertThat(tax.reader.release(version).orElseThrow().publishedAt())
        .isEqualTo(T0.plus(Duration.ofMinutes(42)));
  }

  @Test
  @DisplayName(
      "T-BC02-A03 AC-BC02-06 publishing without any change set fails TAXONOMY_CHANGE_SET_EMPTY and records no event")
  void publishWithoutChangeSet() {
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
    assertThat(tax.events.events()).isEmpty();
    assertThat(tax.releases.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-A03 AC-BC02-06 publishing a change set whose proposals were all withdrawn fails TAXONOMY_CHANGE_SET_EMPTY")
  void publishEmptiedChangeSet() {
    tax.givenCurrentVersion(1);
    ProposedChangeId id = tax.givenProposedSkill("S1", "لحام", "Welding");
    assertSuccess(tax.bus.send(new WithdrawProposalCommand(id, ADMIN)));
    tax.events.clear();

    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
    assertThat(tax.events.events()).isEmpty();
    assertThat(tax.reader.currentVersion()).isEqualTo(new TaxonomyVersion(1));
  }

  @Test
  @DisplayName(
      "AC-BC02-06 release versions are contiguous and strictly increasing, starting at 1, one TaxonomyUpdated per release")
  void versionsContiguous() {
    for (int i = 1; i <= 4; i++) {
      assertThat(tax.givenReleaseWithSkill("S" + i)).isEqualTo(new TaxonomyVersion(i));
    }

    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .extracting(e -> e.taxonomyVersion().value())
        .containsExactly(1L, 2L, 3L, 4L);
    assertThat(tax.releases.all())
        .extracting(r -> r.version().value())
        .containsExactly(1L, 2L, 3L, 4L);
  }

  @Test
  @DisplayName(
      "AC-BC02-06 after a publish the next proposal opens a NEW change set (the published one stays PUBLISHED)")
  void nextProposalOpensNewChangeSet() {
    tax.givenReleaseWithSkill("S1");
    UUID first = tax.changeSets.all().get(0).id().value();

    tax.givenProposedSkill("S2", "نجارة", "Carpentry");

    assertThat(assertSuccess(tax.administration.currentChangeSet()).changeSetId())
        .isNotEqualTo(first);
    assertThat(tax.changeSets.all()).hasSize(2);
  }

  @Test
  @DisplayName(
      "AC-BC02-10 PublishTaxonomyRelease by a JOB_SEEKER fails TAXONOMY_FORBIDDEN and publishes nothing")
  void publishForbidden() {
    tax.givenProposedSkill("S1", "لحام", "Welding");

    assertFailure(
        tax.bus.send(new PublishTaxonomyReleaseCommand(JOB_SEEKER)), "TAXONOMY_FORBIDDEN");
    assertThat(tax.events.events()).isEmpty();
    assertThat(tax.releases.all()).isEmpty();
    assertThat(tax.changeSets.findOpen()).isPresent();
  }

  @Test
  @DisplayName(
      "T-BC02-A10 AC-BC02-05 TaxonomyAdministration.publishRelease(AdminId(a)) from BC-14 publishes like A02 with publishedBy = UserAccountId(a)")
  void publishThroughAdministration() {
    givenVersion3WithTwoProposals();
    UUID a = UUID.fromString("00000000-0000-4000-a000-00000000b014");

    TaxonomyVersion version = assertSuccess(tax.administration.publishRelease(new AdminId(a)));

    assertThat(version).isEqualTo(new TaxonomyVersion(4));
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.taxonomyVersion()).isEqualTo(new TaxonomyVersion(4));
          assertThat(e.changes()).hasSize(2);
          assertThat(e.aggregateId()).isEqualTo("taxonomy");
        });
    assertThat(tax.releases.findByVersion(version).orElseThrow().publishedBy())
        .isEqualTo(new UserAccountId(a));
    assertThat(tax.reader.findSkill(skill("S-NEW"))).isPresent();
    assertThat(tax.changeSets.findOpen()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-A10 AC-BC02-06 TaxonomyAdministration.publishRelease with nothing proposed fails TAXONOMY_CHANGE_SET_EMPTY")
  void administrationPublishEmpty() {
    assertFailure(
        tax.administration.publishRelease(
            new AdminId(UUID.fromString("00000000-0000-4000-a000-00000000b015"))),
        "TAXONOMY_CHANGE_SET_EMPTY");
    assertThat(tax.events.events()).isEmpty();
  }
}
