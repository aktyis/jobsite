package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.confirmed;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.skill;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.Fixtures.Posting;
import org.jobsite.cvjobanalysis.application.CvJobAnalysisSettings;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6: #36 -> {@code ScheduleReNormalization} -> tasks -> {@code ReNormalizationWorker}
 * (AC-BC09-19, Q-BC09-P09).
 */
@Tag("BC-09")
class ReNormalizationAcceptanceTest {

  private static TaxonomyChange change(TaxonomyItemType type, String code, ChangeType what) {
    return new TaxonomyChange(type, code, what);
  }

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seekerA = h.newSeeker();
  private final JobSeekerId seekerB = h.newSeeker();
  private final JobPostingId job = h.newPosting();
  private final EmployerId employer = h.newEmployer();

  /** A uses S-ACCOUNTING, B only S-SQL, the job S-ACCOUNTING; all built at taxonomy version 4. */
  private void givenProfiles() {
    h.seekerProfiles
        .profile(confirmed(seekerA, 7, skill(Codes.ACCOUNTING, SkillImportance.PRIMARY)))
        .profile(confirmed(seekerB, 3, skill(Codes.SQL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seekerA));
    assertSuccess(h.profileUpdate(seekerB));
    h.jobPostings.posting(
        Posting.employer(job, employer)
            .occupation(Codes.ACCOUNTANT)
            .skill(Codes.ACCOUNTING, SkillImportance.REQUIRED)
            .build());
    assertSuccess(h.publishJob(job, employer));
    h.events.clear();
  }

  private List<UUID> targets() {
    return h.tasks.all().stream().map(ReNormalizationTask::targetId).toList();
  }

  @Test
  @DisplayName(
      "T-BC09-A23 AC-BC09-19 a retired skill schedules a task only for the seeker and the job that use it; the worker rebuilds them (one #12, one #13); the other seeker is untouched")
  void onlyAffectedProfilesAreRebuilt() {
    givenProfiles();
    h.taxonomy.version(5).retire(Codes.ACCOUNTING);

    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.RETIRED)));

    assertThat(targets()).containsExactlyInAnyOrder(seekerA.value(), job.value());
    assertThat(h.tasks.all())
        .allSatisfy(t -> {
          assertThat(t.taxonomyVersion().value()).isEqualTo(5);
          assertThat(h.tasks.state(t.id()).status()).isEqualTo("PENDING");
        });
    assertThat(h.tasks.all())
        .extracting(ReNormalizationTask::targetType)
        .containsExactlyInAnyOrder(TaskTargetType.SEEKER, TaskTargetType.JOB);
    assertThat(h.events.events()).as("scheduling itself publishes nothing").isEmpty();

    h.worker.processNext();

    assertThat(h.published(SeekerMatchingProfileUpdated.class))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.jobSeekerId()).isEqualTo(seekerA);
          assertThat(e.profileVersion()).isEqualTo(2);
        });
    assertThat(h.published(JobRequirementProfileUpdated.class))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.jobPostingId()).isEqualTo(job);
          assertThat(e.profileVersion()).isEqualTo(2);
        });
    assertThat(h.seekerView(seekerA).taxonomyVersion().value()).isEqualTo(5);
    assertThat(h.seekerView(seekerA).skills()).as("a RETIRED code stays in the profile").hasSize(1);
    assertThat(h.seekerView(seekerB).profileVersion()).isEqualTo(1);
    assertThat(h.tasks.all())
        .allSatisfy(t -> assertThat(h.tasks.state(t.id()).status()).isEqualTo("DONE"));
    assertThat(h.events.events()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC09-A23 AC-BC09-19 renamed and synonym-changed codes trigger a rebuild too; an ADDED code, an unused code and a repeated worker run do not")
  void policyOfWhatTriggers() {
    givenProfiles();
    h.taxonomy.version(5);

    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.ADDED)));
    assertThat(h.tasks.all()).as("ADDED never triggers").isEmpty();
    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-WELDING", ChangeType.RETIRED)));
    assertThat(h.tasks.all()).as("no profile uses S-WELDING").isEmpty();
    assertSuccess(
        h.taxonomyUpdated(
            5, change(TaxonomyItemType.OCCUPATION, "S-ACCOUNTING", ChangeType.RETIRED)));
    assertThat(h.tasks.all()).as("the item type is part of the code").isEmpty();

    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.RENAMED)));
    assertThat(h.tasks.all()).hasSize(2);
    h.worker.processNext();
    int events = h.events.events().size();
    h.worker.processNext();
    assertThat(h.events.events()).as("done tasks are not processed again").hasSize(events);
  }

  @Test
  @DisplayName("T-BC09-A24 INV-BC09-13 the same #36 delivered twice creates each task once")
  void tasksAreNotDuplicated() {
    givenProfiles();
    h.taxonomy.version(5);
    TaxonomyChange c = change(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.SYNONYM_CHANGED);

    assertSuccess(h.taxonomyUpdated(5, c));
    assertSuccess(h.taxonomyUpdated(5, c));

    assertThat(h.tasks.all()).hasSize(2);
    h.worker.processNext();
    assertThat(h.published(SeekerMatchingProfileUpdated.class)).hasSize(1);
    assertThat(h.published(JobRequirementProfileUpdated.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A31 AC-BC09-19 XR-24 a change set with only REFERENCE_ITEM changes is a successful no-op; in a mixed change set only the skill change counts")
  void referenceItemsAreIgnored() {
    givenProfiles();
    h.taxonomy.version(5);

    assertSuccess(
        h.taxonomyUpdated(
            5, change(TaxonomyItemType.REFERENCE_ITEM, "GOVERNORATE:HEBRON", ChangeType.RENAMED)));
    assertThat(h.tasks.all()).isEmpty();

    assertSuccess(
        h.taxonomyUpdated(
            6,
            change(TaxonomyItemType.REFERENCE_ITEM, "GOVERNORATE:HEBRON", ChangeType.RENAMED),
            change(TaxonomyItemType.SKILL, "S-SQL", ChangeType.SYNONYM_CHANGED)));

    assertThat(targets()).containsExactly(seekerB.value());
    assertThat(h.tasks.all().get(0).taxonomyVersion().value()).isEqualTo(6);
  }

  @Test
  @DisplayName(
      "T-BC09-A23 Q-BC09-P09 a task whose seeker BC-04 no longer knows fails at once with the error code only")
  void businessFailureFailsAtOnce() {
    givenProfiles();
    h.taxonomy.version(5);
    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-SQL", ChangeType.RETIRED)));
    h.seekerProfiles.forget(seekerB);

    h.worker.processNext();

    ReNormalizationTask t = h.tasks.all().get(0);
    assertThat(h.tasks.state(t.id()).status()).isEqualTo("FAILED");
    assertThat(h.tasks.state(t.id()).lastError()).isEqualTo("CV_JOB_ANALYSIS_SEEKER_NOT_FOUND");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A23 Q-BC09-P09 an unavailable upstream keeps the task PENDING with attempts + 1 until the 5th attempt, then FAILED")
  void unavailableIsRetriedFiveTimes() {
    givenProfiles();
    h.taxonomy.version(5);
    assertSuccess(
        h.taxonomyUpdated(5, change(TaxonomyItemType.SKILL, "S-SQL", ChangeType.RETIRED)));
    h.seekerProfiles.unavailable(seekerB);
    ReNormalizationTask t = h.tasks.all().get(0);

    for (int attempt = 1; attempt <= 4; attempt++) {
      h.worker.processNext();
      assertThat(h.tasks.state(t.id()).status())
          .as("after attempt %d", attempt)
          .isEqualTo("PENDING");
      assertThat(h.tasks.state(t.id()).attempts()).isEqualTo(attempt);
    }
    h.worker.processNext();

    assertThat(h.tasks.state(t.id()).status()).isEqualTo("FAILED");
    assertThat(h.tasks.state(t.id()).attempts()).isEqualTo(5);
    assertThat(h.tasks.state(t.id()).lastError()).isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
  }

  @Test
  @DisplayName(
      "T-BC09-A23 a worker run handles at most the configured batch of tasks (batch 1: one per run)")
  void batchLimit() {
    CvJobAnalysisHarness small = new CvJobAnalysisHarness(new CvJobAnalysisSettings(1));
    small
        .seekerProfiles
        .profile(confirmed(seekerA, 7, skill(Codes.ACCOUNTING, SkillImportance.PRIMARY)))
        .profile(confirmed(seekerB, 3, skill(Codes.ACCOUNTING, SkillImportance.PRIMARY)));
    assertSuccess(small.profileUpdate(seekerA));
    assertSuccess(small.profileUpdate(seekerB));
    small.taxonomy.version(5);
    assertSuccess(
        small.taxonomyUpdated(
            5, change(TaxonomyItemType.SKILL, "S-ACCOUNTING", ChangeType.RETIRED)));
    long before = small.published(SeekerMatchingProfileUpdated.class).size();

    small.worker.processNext();
    assertThat(small.published(SeekerMatchingProfileUpdated.class)).hasSize((int) before + 1);
    assertThat(small.tasks.pendingCount()).isEqualTo(1);

    small.worker.processNext();
    assertThat(small.published(SeekerMatchingProfileUpdated.class)).hasSize((int) before + 2);
    assertThat(small.tasks.pendingCount()).isZero();
  }

  @Test
  @DisplayName("T-BC09-A23 a worker run without pending tasks does nothing")
  void idleWorker() {
    h.worker.processNext();

    assertThat(h.events.events()).isEmpty();
  }
}
