package org.jobsite.kernel.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.kernel.fixture.SampleIntegrationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Foundations §5.4, §6.1: EventEnvelope (K-30). */
@Tag("KERNEL")
class EventEnvelopeTest {

  private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
  private static final UUID CORRELATION = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
  private static final UUID CAUSATION = UUID.fromString("00000000-0000-0000-0000-0000000000ca");
  private static final Instant AT = Instant.parse("2026-11-30T09:30:00Z");
  private static final SampleIntegrationEvent PAYLOAD = new SampleIntegrationEvent("agg-1");

  private static EventEnvelope<SampleIntegrationEvent> envelope(
      UUID eventId,
      String eventType,
      int version,
      Instant occurredAt,
      String aggregateType,
      String aggregateId,
      UUID correlationId,
      UUID causationId,
      SampleIntegrationEvent payload) {
    return new EventEnvelope<>(
        eventId,
        eventType,
        version,
        occurredAt,
        aggregateType,
        aggregateId,
        correlationId,
        causationId,
        payload);
  }

  @Test
  @DisplayName("T-KRN-101 K-30 a complete envelope keeps every field; causationId may be null")
  void completeEnvelope() {
    EventEnvelope<SampleIntegrationEvent> withCause =
        envelope(
            EVENT_ID, "SampleHappened", 1, AT, "Sample", "agg-1", CORRELATION, CAUSATION, PAYLOAD);
    EventEnvelope<SampleIntegrationEvent> withoutCause =
        envelope(EVENT_ID, "SampleHappened", 2, AT, "Sample", "agg-1", CORRELATION, null, PAYLOAD);

    assertThat(withCause.eventId()).isEqualTo(EVENT_ID);
    assertThat(withCause.eventType()).isEqualTo("SampleHappened");
    assertThat(withCause.version()).isEqualTo(1);
    assertThat(withCause.occurredAt()).isEqualTo(AT);
    assertThat(withCause.aggregateType()).isEqualTo("Sample");
    assertThat(withCause.aggregateId()).isEqualTo("agg-1");
    assertThat(withCause.correlationId()).isEqualTo(CORRELATION);
    assertThat(withCause.causationId()).isEqualTo(CAUSATION);
    assertThat(withCause.payload()).isEqualTo(PAYLOAD);
    assertThat(withoutCause.causationId()).isNull();
  }

  @Test
  @DisplayName(
      "T-KRN-102 K-30 the envelope rejects null eventId, eventType, occurredAt, aggregateType, aggregateId, correlationId, payload")
  void rejectsNulls() {
    assertRejected(() ->
        envelope(null, "SampleHappened", 1, AT, "Sample", "agg-1", CORRELATION, null, PAYLOAD));
    assertRejected(
        () -> envelope(EVENT_ID, null, 1, AT, "Sample", "agg-1", CORRELATION, null, PAYLOAD));
    assertRejected(() ->
        envelope(
            EVENT_ID, "SampleHappened", 1, null, "Sample", "agg-1", CORRELATION, null, PAYLOAD));
    assertRejected(() ->
        envelope(EVENT_ID, "SampleHappened", 1, AT, null, "agg-1", CORRELATION, null, PAYLOAD));
    assertRejected(() ->
        envelope(EVENT_ID, "SampleHappened", 1, AT, "Sample", null, CORRELATION, null, PAYLOAD));
    assertRejected(
        () -> envelope(EVENT_ID, "SampleHappened", 1, AT, "Sample", "agg-1", null, null, PAYLOAD));
    assertRejected(() ->
        envelope(EVENT_ID, "SampleHappened", 1, AT, "Sample", "agg-1", CORRELATION, null, null));
  }

  @ParameterizedTest(name = "version {0}")
  @ValueSource(ints = {0, -1})
  @DisplayName(
      "T-KRN-103 K-30 the envelope rejects a version below 1 with IllegalArgumentException")
  void rejectsVersionBelowOne(int version) {
    assertThatThrownBy(() ->
            envelope(
                EVENT_ID,
                "SampleHappened",
                version,
                AT,
                "Sample",
                "agg-1",
                CORRELATION,
                null,
                PAYLOAD))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void assertRejected(Runnable construction) {
    assertThatThrownBy(construction::run)
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }
}
