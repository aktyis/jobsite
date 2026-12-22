package org.jobsite.activitytracking.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.activitytracking.application.command.PurgeActivityBatchCommand;
import org.jobsite.activitytracking.application.command.PurgeActivityBatchHandler;
import org.jobsite.activitytracking.application.query.GetRetentionPolicyHandler;
import org.jobsite.activitytracking.application.query.GetRetentionPolicyQuery;
import org.jobsite.activitytracking.application.query.PurgeRunViews;
import org.jobsite.activitytracking.application.query.RetentionRuleView;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ContractsAndHandlersTest {

  private static final class RecordingRecords implements ActivityRecordRepository {
    int deleteCalls;

    @Override
    public boolean append(ActivityRecord record) {
      return true;
    }

    @Override
    public java.util.Optional<ActivityActorType> findActorTypeOfActivation(UUID userAccountId) {
      return java.util.Optional.empty();
    }

    @Override
    public int deleteNonBusinessForSeeker(JobSeekerId seeker) {
      return 0;
    }

    @Override
    public int anonymizeBusinessForSeeker(JobSeekerId seeker) {
      return 0;
    }

    @Override
    public int deleteExpiredBatch(ActivityType type, Instant cutoff, int limit) {
      deleteCalls++;
      return 7;
    }
  }

  @Test
  @DisplayName("T-BC10-U21 INV-BC10-11 BehaviorSignalRecorded.aggregateId() is the jobSeekerId")
  void signalAggregateIdIsTheSeeker() {
    JobSeekerId s = new JobSeekerId(UUID.randomUUID());
    BehaviorSignalRecorded e =
        new BehaviorSignalRecorded(
            s, "SAVED", new JobPostingId(UUID.randomUUID()), 3.0, Instant.EPOCH);
    assertThat(e.aggregateId()).isEqualTo(s.toString());
  }

  @Test
  @DisplayName(
      "INV-BC10-06 a purge batch of a business type deletes nothing and never reaches the store")
  void businessTypesAreNeverBatchDeleted() {
    RecordingRecords records = new RecordingRecords();
    PurgeActivityBatchHandler handler = new PurgeActivityBatchHandler(records);
    assertThat(
            handler
                .handle(new PurgeActivityBatchCommand(ActivityType.JOB_APPLIED, Instant.now(), 5))
                .value())
        .isZero();
    assertThat(records.deleteCalls).isZero();
    assertThat(
            handler
                .handle(new PurgeActivityBatchCommand(ActivityType.JOB_VIEWED, Instant.now(), 5))
                .value())
        .isEqualTo(7);
    assertThat(records.deleteCalls).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC10-06 retention rules list all 19 types: business BUSINESS_KEPT, others an ISO-8601 duration")
  void retentionRules() {
    var rules =
        new GetRetentionPolicyHandler(RetentionPolicy.defaults())
            .handle(new GetRetentionPolicyQuery())
            .value();
    assertThat(rules).hasSize(19);
    assertThat(rules)
        .filteredOn(RetentionRuleView::businessKept)
        .extracting(RetentionRuleView::activityType)
        .containsExactlyInAnyOrder(
            "JOB_PUBLISHED", "MATCH_GENERATED", "JOB_APPLIED", "CANDIDATE_HIRED");
    assertThat(rules)
        .filteredOn(r -> r.businessKept())
        .allMatch(r -> r.retention().equals(RetentionRuleView.BUSINESS_KEPT));
    assertThat(rules)
        .filteredOn(r -> !r.businessKept())
        .allMatch(r -> r.retention().equals("PT8760H"));
  }

  @Test
  @DisplayName("PurgeRunViews lists only non-zero counts and the status name")
  void viewOmitsZeroCounts() {
    PurgeRun run =
        PurgeRun.start(UUID.randomUUID(), Instant.EPOCH)
            .complete(
                Instant.EPOCH.plusSeconds(1),
                java.util.Map.of(ActivityType.JOB_VIEWED, 0L, ActivityType.JOB_SAVED, 2L));
    var view = PurgeRunViews.of(run);
    assertThat(view.deletedCounts()).containsOnlyKeys("JOB_SAVED");
    assertThat(view.totalDeleted()).isEqualTo(2);
    assertThat(view.status()).isEqualTo("COMPLETED");
  }
}
