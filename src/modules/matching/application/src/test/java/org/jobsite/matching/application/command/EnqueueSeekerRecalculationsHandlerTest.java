package org.jobsite.matching.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.Stubs;
import org.jobsite.matching.application.Stubs.Call;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.junit.jupiter.api.Test;

class EnqueueSeekerRecalculationsHandlerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private final List<Call> log = new ArrayList<>();

  private static JobSeekerId seeker(int n) {
    return new JobSeekerId(new UUID(0, n));
  }

  private EnqueueSeekerRecalculationsHandler handler(List<JobSeekerId> ids) {
    CommandDependencies d =
        new CommandDependencies(
            null,
            null,
            null,
            null,
            null,
            null,
            Stubs.of(
                SeekerMatchingViewRepository.class,
                log,
                c -> c.method().equals("findAllIds") ? ids : Stubs.DEFAULT),
            null,
            null,
            null,
            Stubs.of(RecalculationTaskRepository.class, log),
            null,
            null,
            null,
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
    return new EnqueueSeekerRecalculationsHandler(d);
  }

  @Test
  void aFullBatchReturnsTheLastIdAsCursorAndEnqueuesEverySeeker() {
    var result =
        handler(List.of(seeker(1), seeker(2)))
            .handle(new EnqueueSeekerRecalculations(seeker(0), 2));
    assertThat(result.value()).contains(seeker(2));
    List<Call> enqueued = log.stream().filter(c -> c.method().equals("enqueue")).toList();
    assertThat(enqueued).hasSize(2);
    assertThat(enqueued.get(0).args()).containsExactly(TaskType.SEEKER, seeker(1).value(), NOW);
    assertThat(enqueued.get(1).args()).containsExactly(TaskType.SEEKER, seeker(2).value(), NOW);
    assertThat(log.get(0).args()).containsExactly(seeker(0), 2);
  }

  @Test
  void aShortBatchIsTheLastOne() {
    var result = handler(List.of(seeker(1))).handle(new EnqueueSeekerRecalculations(null, 2));
    assertThat(result.value()).isEqualTo(Optional.empty());
    assertThat(log.stream().filter(c -> c.method().equals("enqueue"))).hasSize(1);
  }

  @Test
  void noSeekersIsTheLastOneToo() {
    var result = handler(List.of()).handle(new EnqueueSeekerRecalculations(null, 1));
    assertThat(result.value()).isEmpty();
    assertThat(log.stream().filter(c -> c.method().equals("enqueue"))).isEmpty();
  }
}
