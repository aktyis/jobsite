package org.jobsite.taxonomy.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.domain.model.ReleaseVersionTakenException;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link PublishTaxonomyReleaseHandler} branches (code review S7; Q-BC02-P07). */
@Tag("BC-02")
class PublishTaxonomyReleaseHandlerTest extends HandlerTestSupport {

  @BeforeEach
  void baseline() {
    // Baseline release 1 exists (V5).
    releases.byVersion.put(1L, null);
  }

  private org.jobsite.buildingblocks.domain.Result<TaxonomyVersion> publish() {
    return publishHandler().handle(new PublishTaxonomyReleaseCommand(admin()));
  }

  @Test
  void publishesTheNextVersionAndWritesOneEvent() {
    draftWithSkills("S1", "S2");

    var result = publish();

    assertThat(result.value()).isEqualTo(new TaxonomyVersion(2));
    assertThat(skills.findByCode(new SkillCode("S1"))).isPresent();
    assertThat(releases.byVersion.get(2L).changes()).hasSize(2);
    assertThat(changeSets.stored.isOpen()).isFalse();
    assertThat(changeSets.stored.publishedVersion()).isEqualTo(new TaxonomyVersion(2));
    assertThat(events.published)
        .singleElement()
        .isInstanceOfSatisfying(
            TaxonomyUpdated.class,
            e -> {
              assertThat(e.taxonomyVersion()).isEqualTo(new TaxonomyVersion(2));
              assertThat(e.changes()).hasSize(2);
            });
  }

  @Test
  void nonAdminIsForbiddenBeforeAnythingIsRead() {
    changeSets.forUpdate =
        id -> {
          throw new AssertionError("must not lock before the admin check");
        };
    draftWithSkills("S1");

    assertFailure(
        publishHandler().handle(new PublishTaxonomyReleaseCommand(jobSeeker())),
        TaxonomyErrors.FORBIDDEN);
    assertThat(events.published).isEmpty();
  }

  @Test
  void noDraftIsChangeSetEmpty() {
    assertFailure(publish(), TaxonomyErrors.CHANGE_SET_EMPTY);
  }

  @Test
  void draftWithoutProposalsIsChangeSetEmpty() {
    draftWithSkills();
    assertFailure(publish(), TaxonomyErrors.CHANGE_SET_EMPTY);
  }

  @Test
  void lockedRowGoneIsConcurrentPublish() {
    draftWithSkills("S1");
    changeSets.forUpdate = id -> Optional.empty();

    assertFailure(publish(), TaxonomyErrors.CONCURRENT_PUBLISH);
    assertThat(events.published).isEmpty();
  }

  @Test
  void lockedRowNoLongerOpenIsConcurrentPublish() {
    TaxonomyChangeSet other = draftWithSkills("S1");
    assertThat(other.markPublished(new TaxonomyVersion(2), NOW).isSuccess()).isTrue();
    TaxonomyChangeSet stillOpenView = draftWithSkills("S9");
    changeSets.stored = stillOpenView;
    changeSets.forUpdate = id -> Optional.of(other);

    assertFailure(publish(), TaxonomyErrors.CONCURRENT_PUBLISH);
    assertThat(releases.byVersion).doesNotContainKey(2L);
  }

  @Test
  void lockedSetEmptiedMeanwhileIsChangeSetEmpty() {
    draftWithSkills("S1");
    TaxonomyChangeSet emptied = TaxonomyChangeSet.open(changeSets.stored.id(), NOW);
    changeSets.forUpdate = id -> Optional.of(emptied);

    assertFailure(publish(), TaxonomyErrors.CHANGE_SET_EMPTY);
  }

  @Test
  void releaseVersionTakenIsConcurrentPublish() {
    draftWithSkills("S1");
    releases.onSave = new ReleaseVersionTakenException(new TaxonomyVersion(2), null);

    assertFailure(publish(), TaxonomyErrors.CONCURRENT_PUBLISH);
    assertThat(events.published).isEmpty();
  }

  @Test
  void lostWriteRaceIsConcurrentPublish() {
    draftWithSkills("S1");
    skills.onSave = new TaxonomyWriteConflictException("stale", null);

    assertFailure(publish(), TaxonomyErrors.CONCURRENT_PUBLISH);
    assertThat(events.published).isEmpty();
  }

  @Test
  void changeSetSaveConflictIsConcurrentPublish() {
    draftWithSkills("S1");
    changeSets.onSave = new TaxonomyWriteConflictException("stale", null);

    assertFailure(publish(), TaxonomyErrors.CONCURRENT_PUBLISH);
    assertThat(events.published).isEmpty();
  }

  @Test
  void applierFailureIsReturnedAndNothingIsSaved() {
    draftWithSkills("S1");
    // The code was published by someone else meanwhile: the re-check fails.
    skills.save(
        org.jobsite.taxonomy.domain.model.Skill.add(
            new SkillCode("S1"),
            new org.jobsite.buildingblocks.sharedkernel.LocalizedText("م", "S"),
            org.jobsite.taxonomy.domain.model.SkillType.HARD,
            java.util.List.of(),
            null,
            new TaxonomyVersion(1)));

    assertFailure(publish(), TaxonomyErrors.CODE_ALREADY_EXISTS);
    assertThat(releases.byVersion).doesNotContainKey(2L);
    assertThat(events.published).isEmpty();
  }
}
