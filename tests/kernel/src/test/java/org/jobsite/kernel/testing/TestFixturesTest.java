package org.jobsite.kernel.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.kernel.fixture.SampleIntegrationEvent;
import org.jobsite.kernel.fixture.VersionedIntegrationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.9: test fixtures are tested like the rest of the kernel (no K-ID). */
@Tag("KERNEL")
class TestFixturesTest {

  private static final Instant T0 = Instant.parse("2026-11-30T09:00:00Z");

  @Test
  @DisplayName("T-KRN-127 §5.9 MutableClock returns its fixed instant until advanced")
  void mutableClock() {
    MutableClock clock = new MutableClock(T0);

    assertThat(clock.instant()).isEqualTo(T0);
    assertThat(clock.millis()).isEqualTo(T0.toEpochMilli());

    clock.advance(Duration.ofMinutes(5));

    assertThat(clock.instant()).isEqualTo(T0.plusSeconds(300));
    assertThat(clock.millis()).isEqualTo(T0.plusSeconds(300).toEpochMilli());
  }

  @Test
  @DisplayName("T-KRN-128 §5.9 SequentialIdGenerator yields distinct, deterministic UUIDs")
  void sequentialIdGenerator() {
    IdGenerator first = new SequentialIdGenerator();
    IdGenerator second = new SequentialIdGenerator();
    Set<UUID> seen = new HashSet<>();

    for (int i = 0; i < 50; i++) {
      UUID a = first.newUuid();
      assertThat(second.newUuid()).isEqualTo(a);
      assertThat(seen.add(a)).isTrue();
    }
  }

  @Test
  @DisplayName(
      "T-KRN-129 §5.9 RecordingEventPublisher captures events in order, filters by type and clears")
  void recordingEventPublisher() {
    RecordingEventPublisher recorder = new RecordingEventPublisher();
    EventPublisher publisher = recorder;
    SampleIntegrationEvent a = new SampleIntegrationEvent("a");
    VersionedIntegrationEvent b = new VersionedIntegrationEvent("b");
    SampleIntegrationEvent c = new SampleIntegrationEvent("c");

    publisher.publish(a);
    publisher.publishAll(List.of(b, c));

    assertThat(recorder.events()).containsExactly(a, b, c);
    assertThat(recorder.eventsOfType(SampleIntegrationEvent.class)).containsExactly(a, c);

    recorder.clear();

    assertThat(recorder.events()).isEmpty();
  }
}
