package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.confirmed;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.skill;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness.Cv;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 (SAGA-AD-5): #8 -> {@code PurgeSeekerData} + #46(CVA) in one transaction, the purge
 * guard (AC-BC09-20, 28; T-SAGA-AccountDeletion-13 and -20). A37 (layering) is in the integration
 * project.
 */
@Tag("BC-09")
class PurgeAcceptanceTest {

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seeker = h.newSeeker();
  private final JobSeekerId other = h.newSeeker();

  private Cv cv(String skillText) {
    return h.givenCv(Language.EN, mention(FieldSection.SKILL, skillText, 85));
  }

  /**
   * Seeker with 2 parsed resumes, a profile and a pending SEEKER task; {@code other} has a profile.
   */
  private ReNormalizationTask givenSeekerData() {
    h.givenParsed(seeker, cv("Excel"));
    h.givenParsed(seeker, cv("SQL"));
    h.seekerProfiles
        .profile(confirmed(seeker, 7, skill(Codes.ACCOUNTING, SkillImportance.PRIMARY)))
        .profile(confirmed(other, 3, skill(Codes.ACCOUNTING, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));
    assertSuccess(h.profileUpdate(other));
    h.taxonomy.version(5);
    assertSuccess(
        h.taxonomyUpdated(
            5, new TaxonomyChange(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.RETIRED)));
    assertThat(h.tasks.all()).hasSize(2);
    h.events.clear();
    return h.tasks.all().stream()
        .filter(t -> t.targetId().equals(seeker.value()))
        .findFirst()
        .orElseThrow();
  }

  private List<SeekerDataPurged> acks() {
    return h.published(SeekerDataPurged.class);
  }

  @Test
  @DisplayName(
      "T-BC09-A25 AC-BC09-20 INV-BC09-18 #8 deletes all parsed CV data, the profile and the pending task of the seeker and publishes exactly one #46(CVA); other seekers are untouched")
  void purgesEverythingOfOneSeeker() {
    givenSeekerData();
    h.clock.advance(Duration.ofHours(1));

    Result<Void> r = h.purge(seeker);

    assertSuccess(r);
    assertThat(h.parsedResumes.forSeeker(seeker)).isEmpty();
    assertThat(h.seekerAnalyses.findById(seeker)).isEmpty();
    assertThat(h.tasks.all())
        .extracting(ReNormalizationTask::targetId)
        .containsExactly(other.value());
    assertThat(h.purged.isPurged(seeker)).isTrue();
    assertThat(h.seekerAnalyses.findById(other)).isPresent();
    assertThat(h.seekerLock.lockCount(seeker)).as("Q-BC09-P10 seeker lock").isPositive();
    assertThat(acks())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.jobSeekerId()).isEqualTo(seeker);
          assertThat(e.context()).isEqualTo(PurgeContext.CVA);
          assertThat(e.purgedAt()).isEqualTo(h.clock.instant());
          assertThat(e.aggregateId()).isEqualTo(seeker.toString());
        });
    assertThat(h.events.events()).as("no other event").hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A26 INV-BC09-18 a second #8 (new eventId, stalled retry) deletes nothing and is acknowledged again")
  void repeatedDeletionRequestIsAcknowledgedAgain() {
    givenSeekerData();
    assertSuccess(h.purge(seeker));

    Result<Void> r = h.purge(seeker);

    assertSuccess(r);
    assertThat(acks()).hasSize(2);
    assertThat(acks()).allSatisfy(e -> assertThat(e.context()).isEqualTo(PurgeContext.CVA));
    assertThat(h.events.events()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC09-A32 INV-BC09-18 when the #46 publisher fails the whole purge rolls back: rows still present, no tombstone, no ack")
  void publisherFailureRollsBackThePurge() {
    givenSeekerData();
    h.publisher.failOn(SeekerDataPurged.class);

    assertThatThrownBy(() -> h.purge(seeker))
        .as("the publisher failure is infrastructure: not caught, so the kernel inbox retries")
        .isInstanceOf(IllegalStateException.class);
    assertThat(h.parsedResumes.forSeeker(seeker)).hasSize(2);
    assertThat(h.seekerAnalyses.findById(seeker)).isPresent();
    assertThat(h.tasks.forTarget(seeker.value())).hasSize(1);
    assertThat(h.purged.isPurged(seeker)).isFalse();
    assertThat(acks()).isEmpty();

    h.publisher.heal();
    assertSuccess(h.purge(seeker));
    assertThat(h.parsedResumes.forSeeker(seeker)).isEmpty();
    assertThat(acks()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A39 AC-BC09-28 INV-BC09-27 T-SAGA-AccountDeletion-20 after the purge a late #3, #4, #5 (both handlers), #48 and a SEEKER task are successful no-ops that create nothing")
  void lateEventsAfterPurgeCreateNothing() {
    ReNormalizationTask task = givenSeekerData();
    Cv late = cv("Excel");
    assertSuccess(h.purge(seeker));
    int extractions = h.extractor.calls();
    int profileReads = h.seekerProfiles.profileCallsFor(seeker);
    int decisionReads = h.seekerProfiles.decisionCalls();
    long locks = h.seekerLock.lockCount(seeker);

    assertSuccess(h.upload(seeker, late));
    assertSuccess(h.profileUpdate(seeker));
    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_FEEDBACK,
            h.corrected(seeker, late.resumeId(), List.of(UUID.randomUUID()))));
    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_REBUILD,
            h.corrected(seeker, late.resumeId(), List.of(UUID.randomUUID()))));
    assertSuccess(h.deliver(CvJobAnalysisHarness.ON_REACTIVATED, h.reactivated(seeker)));
    h.tasks.enqueue(List.of(task));
    h.worker.processNext();

    assertThat(h.parsedResumes.forSeeker(seeker)).isEmpty();
    assertThat(h.seekerAnalyses.findById(seeker)).isEmpty();
    assertThat(h.published(ResumeParsed.class)).isEmpty();
    assertThat(h.published(ResumeParsingFailed.class)).isEmpty();
    assertThat(h.published(SeekerMatchingProfileUpdated.class))
        .as("the other seeker's own task may run, the purged seeker's does not")
        .noneMatch(e -> e.jobSeekerId().equals(seeker));
    assertThat(h.events.events())
        .as("nothing but the #46 is published for the purged seeker")
        .noneMatch(
            e -> e.aggregateId().equals(seeker.toString()) && !(e instanceof SeekerDataPurged));
    assertThat(h.extractor.calls()).as("the guard runs before any work").isEqualTo(extractions);
    assertThat(h.seekerProfiles.profileCallsFor(seeker))
        .as("the purged seeker is never read from BC-04 (the other seeker's task may be)")
        .isEqualTo(profileReads);
    assertThat(h.seekerProfiles.decisionCalls()).isEqualTo(decisionReads);
    assertThat(h.seekerLock.lockCount(seeker))
        .as("seeker-keyed handlers take the lock")
        .isGreaterThan(locks);
    assertThat(h.tasks.state(task.id()).status()).as("the stale task is DONE").isEqualTo("DONE");
    assertThat(h.purged.isPurged(seeker)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC09-A40 AC-BC09-28 T-SAGA-AccountDeletion-13 #8 for a seeker this module never knew is a success with exactly one #46(CVA)")
  void unknownSeekerIsAcknowledged() {
    Result<Void> r = h.purge(seeker);

    assertSuccess(r);
    assertThat(acks())
        .singleElement()
        .extracting(SeekerDataPurged::context)
        .isEqualTo(PurgeContext.CVA);
    assertThat(h.events.events()).hasSize(1);
    assertThat(h.parsedResumes.all()).isEmpty();
    assertThat(h.purged.isPurged(seeker)).as("the tombstone guards later events").isTrue();
  }

  @Test
  @DisplayName(
      "T-BC09-A40 AC-BC09-28 T-SAGA-AccountDeletion-13 #8 for an already tombstoned seeker (new eventId) is a success with exactly one #46(CVA) and no other change")
  void tombstonedSeekerIsAcknowledged() {
    h.purged.markPurged(seeker, CvJobAnalysisHarness.T0);

    Result<Void> r = h.purge(seeker);

    assertSuccess(r);
    assertThat(acks()).singleElement().extracting(SeekerDataPurged::jobSeekerId).isEqualTo(seeker);
    assertThat(h.events.events()).hasSize(1);
    assertThat(h.purged.purgedAt(seeker))
        .as("the tombstone is kept as it was")
        .isEqualTo(CvJobAnalysisHarness.T0);
  }
}
