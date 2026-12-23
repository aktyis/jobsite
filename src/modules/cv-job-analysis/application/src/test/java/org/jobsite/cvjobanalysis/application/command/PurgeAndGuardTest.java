package org.jobsite.cvjobanalysis.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.application.Stubs;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.cvjobanalysis.domain.port.SeekerLock;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.junit.jupiter.api.Test;

/** The privacy-critical pieces: the seeker lock comes first, a purged seeker is never worked on. */
class PurgeAndGuardTest {

  private static final Instant NOW = Instant.parse("2026-12-23T10:00:00Z");
  private final JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
  private final List<String> order = new ArrayList<>();
  private final Stubs.Stub<SeekerLock> lock = Stubs.of(SeekerLock.class);
  private final Stubs.Stub<PurgedSeekerRepository> purged = Stubs.of(PurgedSeekerRepository.class);

  PurgeAndGuardTest() {
    lock.answer("lock", a -> order.add("lock"));
    purged.answer(
        "isPurged",
        a -> {
          order.add("tombstone");
          return false;
        });
  }

  @Test
  void theGuardLocksBeforeItReadsTheTombstone() {
    assertThat(new PurgeGuard(lock.proxy, purged.proxy).blocks(seeker, "op")).isFalse();
    assertThat(order).containsExactly("lock", "tombstone");
  }

  @Test
  void aPurgedSeekerIsBlocked() {
    purged.answer("isPurged", a -> true);
    assertThat(new PurgeGuard(lock.proxy, purged.proxy).blocks(seeker, "op")).isTrue();
    assertThat(lock.count("lock")).isEqualTo(1);
  }

  @Test
  void purgeLocksDeletesEverythingAndLeavesATombstone() {
    Stubs.Stub<ParsedResumeRepository> resumes = Stubs.of(ParsedResumeRepository.class);
    Stubs.Stub<SeekerAnalysisRepository> analyses = Stubs.of(SeekerAnalysisRepository.class);
    Stubs.Stub<ReNormalizationTaskRepository> tasks = Stubs.of(ReNormalizationTaskRepository.class);
    resumes.answer("deleteAllForSeeker", a -> 2);
    analyses.answer("delete", a -> 1);
    tasks.answer("deleteForSeeker", a -> 4);
    List<Object> marked = new ArrayList<>();
    purged.answer("markPurged", a -> marked.add(a[1]));
    CommandDependencies d =
        new CommandDependencies(
            resumes.proxy,
            analyses.proxy,
            null,
            tasks.proxy,
            purged.proxy,
            lock.proxy,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            Clock.fixed(NOW, ZoneOffset.UTC),
            null,
            null);

    Result<Integer> r = new PurgeSeekerDataHandler(d).handle(new PurgeSeekerData(seeker));

    assertThat(r.value()).isEqualTo(7);
    assertThat(order).containsExactly("lock");
    assertThat(marked).containsExactly(NOW);
  }

  @Test
  void aTaskThatAnotherNodeHoldsOrThatIsNotPendingIsLeftAlone() {
    Stubs.Stub<ReNormalizationTaskRepository> tasks = Stubs.of(ReNormalizationTaskRepository.class);
    ReNormalizationTask task =
        ReNormalizationTask.pending(
            UUID.randomUUID(), TaskTargetType.SEEKER, seeker.value(), new TaxonomyVersion(2));
    tasks.answer("findById", a -> Optional.of(task));
    tasks.answer("claimPending", a -> Optional.empty());
    CommandDependencies d =
        new CommandDependencies(
            null,
            null,
            null,
            tasks.proxy,
            purged.proxy,
            lock.proxy,
            null,
            null,
            org.jobsite.cvjobanalysis.application.Stubs.of(
                    org.jobsite.cvjobanalysis.domain.port.LanguageModel.class)
                .proxy,
            org.jobsite.cvjobanalysis.application.Stubs.of(
                    org.jobsite.cvjobanalysis.domain.port.TaxonomyReader.class)
                .proxy,
            null,
            null,
            new org.jobsite.cvjobanalysis.domain.service.TextSimilarity(),
            Clock.fixed(NOW, ZoneOffset.UTC),
            null,
            null);
    PurgeGuard guard = new PurgeGuard(lock.proxy, purged.proxy);
    var handler =
        new ProcessReNormalizationTaskHandler(
            d, guard, new RebuildSeekerProfileHandler(d, guard), new AnalyzeJobPostingHandler(d));

    Result<Void> r = handler.handle(new ProcessReNormalizationTask(task.id()));

    assertThat(r.isSuccess()).isTrue();
    assertThat(tasks.count("markDone")).isZero();
    assertThat(tasks.count("claimPending")).isEqualTo(1);
    assertThat(order).isEmpty();
  }
}
