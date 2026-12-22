package org.jobsite.matching.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistSize;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.port.SeekerLock;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;
import org.jobsite.matching.domain.repository.MatchOutcomeRepository;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.jobsite.matching.domain.repository.TalentPoolRepository;
import org.junit.jupiter.api.Test;

class PurgeSeekerDataHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final JobSeekerId SEEKER = new JobSeekerId(new UUID(0, 1));
  private static final JobSeekerId OTHER = new JobSeekerId(new UUID(0, 2));

  private final List<Call> log = new ArrayList<>();

  private CommandDependencies deps(
      List<Shortlist> shortlists, List<TalentPool> pools, boolean withCounts) {
    int[] counts =
        withCounts ? new int[] {10, 100, 1000, 10000, 100000, 1000000, 10000000} : new int[7];
    return new CommandDependencies(
        null,
        Stubs.of(
            MatchRepository.class,
            log,
            c -> c.method().equals("deleteBySeeker") ? counts[0] : Stubs.DEFAULT),
        Stubs.of(
            ShortlistRepository.class,
            log,
            c -> c.method().equals("findContaining") ? shortlists : Stubs.DEFAULT),
        Stubs.of(
            TalentPoolRepository.class,
            log,
            c -> c.method().equals("findContaining") ? pools : Stubs.DEFAULT),
        null,
        Stubs.of(
            RecommendationRepository.class,
            log,
            c -> c.method().equals("deleteBySeeker") ? counts[1] : Stubs.DEFAULT),
        Stubs.of(
            SeekerMatchingViewRepository.class,
            log,
            c -> c.method().equals("delete") ? counts[4] : Stubs.DEFAULT),
        null,
        Stubs.of(
            BehaviorProfileRepository.class,
            log,
            c -> c.method().equals("deleteBySeeker") ? counts[2] : Stubs.DEFAULT),
        Stubs.of(
            MatchOutcomeRepository.class,
            log,
            c -> c.method().equals("deleteBySeeker") ? counts[3] : Stubs.DEFAULT),
        Stubs.of(
            RecalculationTaskRepository.class,
            log,
            c -> c.method().equals("deleteForTarget") ? counts[5] : Stubs.DEFAULT),
        Stubs.of(PurgedSeekerRepository.class, log),
        null,
        null,
        null,
        null,
        Stubs.of(SeekerLock.class, log),
        seeker -> withCounts ? counts[6] : 0,
        null,
        0,
        true,
        Clock.fixed(NOW, ZoneOffset.UTC),
        null,
        null);
  }

  private static Shortlist shortlistWith(JobSeekerId seeker, JobSeekerId kept) {
    Shortlist s = Shortlist.open(new JobPostingId(new UUID(1, 1)), new EmployerId(new UUID(2, 2)));
    s.regenerate(List.of(seeker, kept), new ShortlistSize(5), new PolicyVersionNumber(1), NOW);
    return s;
  }

  @Test
  void deletesEverythingCountsItAndWritesTheTombstoneLast() {
    Shortlist s1 = shortlistWith(SEEKER, OTHER);
    Shortlist s2 = shortlistWith(SEEKER, OTHER);
    TalentPool pool = TalentPool.empty(new EmployerId(new UUID(2, 3)));
    pool.add(SEEKER, new UserAccountId(new UUID(3, 3)), NOW);
    var result =
        new PurgeSeekerDataHandler(deps(List.of(s1, s2), List.of(pool), true))
            .handle(new PurgeSeekerData(SEEKER));

    // 2 shortlists + 1 pool + 10 + 100 + 1000 + 10000 + 100000 + 1000000 + 10000000
    assertThat(result.value()).isEqualTo(2 + 1 + 11_111_110);
    assertThat(log.get(0).name()).isEqualTo("SeekerLock.lock");
    assertThat(log.get(0).args()).containsExactly(SEEKER);
    Call last = log.get(log.size() - 1);
    assertThat(last.name()).isEqualTo("PurgedSeekerRepository.markPurged");
    assertThat(last.args()).containsExactly(SEEKER, NOW);
    assertThat(s1.contains(SEEKER)).isFalse();
    assertThat(s2.contains(SEEKER)).isFalse();
    assertThat(s1.contains(OTHER)).isTrue();
    assertThat(s1.manuallyRemoved())
        .as("the removal mark of the seeker is forgotten")
        .doesNotContain(SEEKER);
    assertThat(pool.contains(SEEKER)).isFalse();
    assertThat(log.stream().filter(c -> c.name().equals("ShortlistRepository.save"))).hasSize(2);
    assertThat(log.stream().filter(c -> c.name().equals("TalentPoolRepository.save"))).hasSize(1);
    for (String deleter :
        List.of(
            "MatchRepository.deleteBySeeker",
            "RecommendationRepository.deleteBySeeker",
            "BehaviorProfileRepository.deleteBySeeker",
            "MatchOutcomeRepository.deleteBySeeker",
            "SeekerMatchingViewRepository.delete")) {
      assertThat(log.stream().filter(c -> c.name().equals(deleter)).findFirst().get().args())
          .as(deleter)
          .containsExactly(SEEKER);
    }
    assertThat(
            log.stream()
                .filter(c -> c.name().equals("RecalculationTaskRepository.deleteForTarget"))
                .findFirst()
                .get()
                .args())
        .containsExactly(SEEKER.value());
  }

  @Test
  void purgingAnUnknownSeekerIsASuccessWithZeroAndStillWritesTheTombstone() {
    var result =
        new PurgeSeekerDataHandler(deps(List.of(), List.of(), false))
            .handle(new PurgeSeekerData(SEEKER));
    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value()).isZero();
    assertThat(log.stream().filter(c -> c.name().equals("PurgedSeekerRepository.markPurged")))
        .hasSize(1);
    assertThat(log.stream().filter(c -> c.name().endsWith(".save"))).isEmpty();

    log.clear();
    var again =
        new PurgeSeekerDataHandler(deps(List.of(), List.of(), false))
            .handle(new PurgeSeekerData(SEEKER));
    assertThat(again.isSuccess()).isTrue();
    assertThat(again.value()).isZero();
    assertThat(log.stream().filter(c -> c.name().equals("PurgedSeekerRepository.markPurged")))
        .hasSize(1);
  }
}
