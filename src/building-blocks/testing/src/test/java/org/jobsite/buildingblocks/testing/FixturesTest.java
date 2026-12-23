package org.jobsite.buildingblocks.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestEvents.ThingHappened;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** C6 (questions.md §K P1-KRN-C6): EnvelopeFactory, TestActors and the other fixtures. */
class FixturesTest {

  private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");
  private static final UserAccountId U =
      new UserAccountId(UUID.fromString("00000000-0000-4000-8000-0000000000aa"));

  @Test
  @DisplayName("EnvelopeFactory fills the envelope like the outbox publisher")
  void envelope() {
    MutableClock clock = new MutableClock(T0);
    EnvelopeFactory factory = new EnvelopeFactory(clock, new SequentialIdGenerator());

    EventEnvelope<ThingHappened> e = factory.envelope(new ThingHappened("t-1"));

    assertThat(e.eventType()).isEqualTo("ThingHappened");
    assertThat(e.version()).isEqualTo(2);
    assertThat(e.aggregateType()).isEqualTo("Thing");
    assertThat(e.aggregateId()).isEqualTo("t-1");
    assertThat(e.occurredAt()).isEqualTo(T0);
    assertThat(e.causationId()).isNull();
    assertThat(e.correlationId()).isNotEqualTo(e.eventId());
  }

  @Test
  @DisplayName("EnvelopeFactory.causedBy keeps the correlation and sets causation = cause event id")
  void causedBy() {
    EnvelopeFactory factory = new EnvelopeFactory();
    EventEnvelope<ThingHappened> cause = factory.envelope(new ThingHappened("t-1"));

    EventEnvelope<ThingHappened> effect = factory.causedBy(cause, new ThingHappened("t-2"));

    assertThat(effect.correlationId()).isEqualTo(cause.correlationId());
    assertThat(effect.causationId()).isEqualTo(cause.eventId());
    assertThat(effect.occurredAt()).isEqualTo(EnvelopeFactory.DEFAULT_INSTANT);
  }

  @Test
  @DisplayName(
      "EnvelopeFactory(): ids sequential within one instance, distinct across instances, never the low default range")
  void defaultFactoryIdsDistinctAcrossInstances() {
    EnvelopeFactory a = new EnvelopeFactory();
    EnvelopeFactory b = new EnvelopeFactory();

    EventEnvelope<ThingHappened> a1 = a.envelope(new ThingHappened("t-1"));
    EventEnvelope<ThingHappened> a2 = a.envelope(new ThingHappened("t-1"));
    EventEnvelope<ThingHappened> b1 = b.envelope(new ThingHappened("t-1"));

    assertThat(b1.eventId()).isNotEqualTo(a1.eventId()).isNotEqualTo(a2.eventId());
    assertThat(b1.correlationId()).isNotEqualTo(a1.correlationId());
    long low1 = a1.eventId().getLeastSignificantBits() & Long.MAX_VALUE;
    long low2 = a2.eventId().getLeastSignificantBits() & Long.MAX_VALUE;
    assertThat(low2 - low1).as("sequential within one instance").isEqualTo(2);
    assertThat(a1.eventId().getMostSignificantBits()).isEqualTo(0x4000L);
    for (int i = 0; i < 1000; i++) {
      long base = EnvelopeFactory.randomBase();
      assertThat(base).isGreaterThanOrEqualTo(1L << 32).isLessThan(1L << 57);
      assertThat(base & 0xFFFF).isZero();
    }
  }

  @Test
  @DisplayName("TestActors: employer, partner and back-office actors")
  void actors() {
    assertThat(TestActors.employerOwner(U).roles()).containsExactly(Role.EMPLOYER_OWNER);
    assertThat(TestActors.employerOwner(U).userAccountId()).isEqualTo(U);
    assertThat(TestActors.employerOwner(U).type()).isEqualTo(ActorType.USER);
    assertThat(TestActors.employerRecruiter(U).roles()).containsExactly(Role.EMPLOYER_RECRUITER);
    assertThat(TestActors.partner(U).roles()).containsExactly(Role.PARTNER);
    assertThat(TestActors.admin(U, true).userAccountId()).isEqualTo(U);
    assertThat(TestActors.admin(false).userAccountId()).isEqualTo(TestActors.ADMIN_ACCOUNT);
    assertThat(TestActors.verificationOfficer(true).roles())
        .containsExactly(Role.VERIFICATION_OFFICER);
    assertThat(TestActors.contentEditor(false).mfaVerified()).isFalse();
    assertThat(TestActors.matchingPolicyOwner(true).roles())
        .containsExactly(Role.MATCHING_POLICY_OWNER);
    assertThat(TestActors.user(U, true, Role.JOB_SEEKER, Role.ADMIN).roles()).hasSize(2);
    assertThat(TestActors.guest().type()).isEqualTo(ActorType.GUEST);
    assertThat(TestActors.system().type()).isEqualTo(ActorType.SYSTEM);
  }

  @Test
  @DisplayName("MutableClock: set, and withZone shares the instant")
  void clock() {
    MutableClock clock = new MutableClock(T0);
    var zoned = clock.withZone(ZoneId.of("Asia/Hebron"));

    clock.advance(Duration.ofHours(1));
    assertThat(zoned.instant()).isEqualTo(T0.plusSeconds(3600));
    clock.set(T0);
    assertThat(zoned.instant()).isEqualTo(T0);
    assertThat(zoned.getZone()).isEqualTo(ZoneId.of("Asia/Hebron"));
  }

  @Test
  @DisplayName("SequentialIdGenerator: readable RFC 4122 UUIDs; negative start rejected")
  void ids() {
    assertThat(new SequentialIdGenerator().newUuid().toString())
        .isEqualTo("00000000-0000-4000-8000-000000000001");
    assertThat(new SequentialIdGenerator(16).newUuid().toString()).endsWith("000000000010");
    assertThatThrownBy(() -> new SequentialIdGenerator(-1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
