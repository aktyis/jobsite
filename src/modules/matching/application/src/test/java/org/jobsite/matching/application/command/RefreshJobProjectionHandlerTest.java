package org.jobsite.matching.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.port.JobProfileSnapshot;
import org.jobsite.matching.domain.port.MatchingProfileSource;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.junit.jupiter.api.Test;

class RefreshJobProjectionHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final JobPostingId JOB = new JobPostingId(new UUID(1, 1));
  private static final EmployerId EMPLOYER = new EmployerId(new UUID(2, 2));
  private static final JobRequirementProfile PROFILE =
      new JobRequirementProfile(null, null, null, null, null, null, null, null, null);

  private final List<Call> log = new ArrayList<>();

  private static JobMatchingView stored(int version, boolean recommendable) {
    JobMatchingView v =
        JobMatchingView.unpublished(JOB, NOW).withProfile(PROFILE, version, EMPLOYER, NOW);
    return recommendable ? v.published(EMPLOYER, NOW) : v;
  }

  private RefreshJobProjectionHandler handler(
      JobMatchingView stored, Result<Optional<JobProfileSnapshot>> source) {
    CommandDependencies d =
        new CommandDependencies(
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            Stubs.of(
                JobMatchingViewRepository.class,
                log,
                c -> c.method().equals("findById") ? Optional.ofNullable(stored) : Stubs.DEFAULT),
            null,
            null,
            Stubs.of(RecalculationTaskRepository.class, log),
            null,
            null,
            Stubs.of(MatchingProfileSource.class, log, c -> source),
            null,
            null,
            null,
            null,
            null,
            0,
            true,
            Clock.fixed(NOW, ZoneOffset.UTC),
            null,
            null);
    return new RefreshJobProjectionHandler(d);
  }

  private boolean asked() {
    return log.stream().anyMatch(c -> c.name().equals("MatchingProfileSource.jobProfile"));
  }

  private boolean saved() {
    return log.stream().anyMatch(c -> c.name().equals("JobMatchingViewRepository.save"));
  }

  private static Result<Optional<JobProfileSnapshot>> snapshot(int version) {
    return Result.success(Optional.of(new JobProfileSnapshot(PROFILE, version, EMPLOYER)));
  }

  @Test
  void aVersionThatIsAlreadyStoredIsNotFetchedAgain() {
    assertThat(
            handler(stored(3, true), snapshot(4))
                .handle(new RefreshJobProjection(JOB, 3))
                .isSuccess())
        .isTrue();
    assertThat(asked()).isFalse();
    assertThat(saved()).isFalse();
    handler(stored(3, true), snapshot(4)).handle(new RefreshJobProjection(JOB, 2));
    assertThat(asked()).isFalse();
  }

  @Test
  void aNewerVersionIsFetchedSavedAndAnEnqueuedJobTaskFollowsForARecommendableJob() {
    handler(stored(3, true), snapshot(4)).handle(new RefreshJobProjection(JOB, 4));
    assertThat(asked()).isTrue();
    assertThat(saved()).isTrue();
    Call enqueue = log.stream().filter(c -> c.method().equals("enqueue")).findFirst().orElseThrow();
    assertThat(enqueue.args()).containsExactly(TaskType.JOB, JOB.value(), NOW);
  }

  @Test
  void aJobThatIsNotRecommendableIsSavedWithoutATask() {
    handler(stored(3, false), snapshot(4)).handle(new RefreshJobProjection(JOB, 4));
    assertThat(saved()).isTrue();
    assertThat(log.stream().anyMatch(c -> c.method().equals("enqueue"))).isFalse();
  }

  @Test
  void aSnapshotThatIsNotNewerThanTheStoredViewChangesNothing() {
    handler(stored(4, true), snapshot(4)).handle(new RefreshJobProjection(JOB, 5));
    assertThat(asked()).isTrue();
    assertThat(saved()).isFalse();
  }

  @Test
  void aMissingSnapshotAndAnUpstreamFailureAreHandled() {
    var none =
        handler(null, Result.success(Optional.empty())).handle(new RefreshJobProjection(JOB, 1));
    assertThat(none.isSuccess()).isTrue();
    assertThat(saved()).isFalse();
    var failed =
        handler(null, Result.failure(MatchingErrors.upstreamUnavailable()))
            .handle(new RefreshJobProjection(JOB, 1));
    assertThat(failed.error().code()).isEqualTo(MatchingErrors.upstreamUnavailable().code());
  }

  @Test
  void aJobSeenForTheFirstTimeIsStoredFromTheSnapshot() {
    handler(null, snapshot(1)).handle(new RefreshJobProjection(JOB, 1));
    assertThat(saved()).isTrue();
  }
}
