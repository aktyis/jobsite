package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.kernel.integration.support.FixtureModules.ALPHA;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_AUDIT_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_ON_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.GAMMA_ON_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.GAMMA_ON_STEPPED;
import static org.jobsite.kernel.integration.support.FixtureModules.SUBSCRIBER_REJECTED_CODE;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.messaging.InboxStore;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaItemCreated;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishSteps;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.jobsite.kernel.integration.support.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Foundations §6.3 inbox behaviours K-60 … K-66, plus K-44 during event handling. */
class InboxIT extends KernelIntegrationTest {

  private static final HttpClient HTTP = HttpClient.newHttpClient();

  @Autowired MessageTransport transport;
  @Autowired InboxStore inboxStore;
  @Autowired PlatformTransactionManager transactions;

  private static OutboxRecord record(String item) {
    EventEnvelope<AlphaItemCreated> envelope =
        new EventEnvelope<>(
            UUID.randomUUID(),
            "AlphaItemCreated",
            1,
            Instant.now(),
            "AlphaItem",
            item,
            UUID.randomUUID(),
            null,
            new AlphaItemCreated(item, "direct"));
    long position = 1_000_000_000L + ThreadLocalRandom.current().nextLong(1_000_000_000L);
    return new OutboxRecord(position, envelope, 0);
  }

  private Map<String, Object> alphaEvent(String item) {
    return outbox("kernel_alpha", item, "AlphaItemCreated").get(0);
  }

  @Test
  @DisplayName(
      "T-KRN-161 K-60 delivering the same (real, already delivered) outbox record again results in one handler invocation and one PROCESSED row")
  void duplicateDeliveryHandledOnce() {
    UUID id = UUID.randomUUID();
    String item = id.toString();
    commandBus.send(new AlphaCreateItem(id, "duplicate", Mode.SUCCEED));
    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(inbox("kernel_beta", BETA_ON_CREATED, item))
              .singleElement()
              .satisfies(r -> assertThat(r.get("status")).isEqualTo("PROCESSED"));
          assertThat(alphaEvent(item).get("status")).isEqualTo("PUBLISHED");
        });

    transport.deliver(
        ALPHA, recordFromOutbox(alphaEvent(item), new AlphaItemCreated(item, "duplicate")));

    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(3))
        .until(() ->
            script.invocations(BETA_ON_CREATED, item) == 1
                && inbox("kernel_beta", BETA_ON_CREATED, item).size() == 1);
    assertThat(inbox("kernel_beta", BETA_ON_CREATED, item).get(0).get("status"))
        .isEqualTo("PROCESSED");
    assertThat(handledCount("kernel_beta", BETA_ON_CREATED, item)).isEqualTo(1);
  }

  /** The OutboxRecord of a real kernel_alpha.outbox row (§6.1 columns → envelope fields). */
  private static OutboxRecord recordFromOutbox(Map<String, Object> row, AlphaItemCreated payload) {
    EventEnvelope<AlphaItemCreated> envelope =
        new EventEnvelope<>(
            (UUID) row.get("event_id"),
            (String) row.get("event_type"),
            ((Number) row.get("event_version")).intValue(),
            toInstant(row.get("occurred_at")),
            (String) row.get("aggregate_type"),
            (String) row.get("aggregate_id"),
            (UUID) row.get("correlation_id"),
            (UUID) row.get("causation_id"),
            payload);
    return new OutboxRecord(
        ((Number) row.get("position")).longValue(),
        envelope,
        ((Number) row.get("attempts")).intValue());
  }

  @Test
  @DisplayName(
      "T-KRN-162 K-60 InboxStore.receive returns false for an (eventId, handler) it already has")
  void receiveDedupes() {
    String item = fresh();
    OutboxRecord record = record(item);
    TransactionTemplate tx = new TransactionTemplate(transactions);

    Boolean first = tx.execute(s -> inboxStore.receive(BETA, BETA_ON_CREATED, ALPHA, record));
    Boolean second = tx.execute(s -> inboxStore.receive(BETA, BETA_ON_CREATED, ALPHA, record));

    assertThat(first).isTrue();
    assertThat(second).isFalse();
    assertThat(inbox("kernel_beta", BETA_ON_CREATED, item)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-163 K-61 handlers in the same and in different modules each get their own inbox row and invocation")
  void eachHandlerOwnRow() {
    UUID id = UUID.randomUUID();
    String item = id.toString();

    commandBus.send(new AlphaCreateItem(id, "fan-out", Mode.SUCCEED));

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(handledCount("kernel_beta", BETA_ON_CREATED, item)).isEqualTo(1);
          assertThat(handledCount("kernel_beta", BETA_AUDIT_CREATED, item)).isEqualTo(1);
          assertThat(handledCount("kernel_gamma", GAMMA_ON_CREATED, item)).isEqualTo(1);
        });
    for (String handler : List.of(BETA_ON_CREATED, BETA_AUDIT_CREATED)) {
      assertThat(inbox("kernel_beta", handler, item))
          .singleElement()
          .satisfies(r -> assertThat(r.get("status")).isEqualTo("PROCESSED"));
      assertThat(script.invocations(handler, item)).isEqualTo(1);
    }
    assertThat(inbox("kernel_gamma", GAMMA_ON_CREATED, item))
        .singleElement()
        .satisfies(r -> assertThat(r.get("status")).isEqualTo("PROCESSED"));
    assertThat(script.invocations(GAMMA_ON_CREATED, item)).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-KRN-164 K-62 a throwing handler: its changes and outbox rows roll back, the row is FAILED with attempts=1, then retried after the backoff")
  void throwingHandlerRetried() {
    UUID id = UUID.randomUUID();
    String item = id.toString();
    script.script(BETA_ON_CREATED, item, Outcome.THROW);

    commandBus.send(new AlphaCreateItem(id, "throws-once", Mode.SUCCEED));

    Map<String, Object> failed =
        await(Duration.ofSeconds(15))
            .until(
                () -> {
                  List<Map<String, Object>> rows = inbox("kernel_beta", BETA_ON_CREATED, item);
                  return rows.isEmpty() || !"FAILED".equals(rows.get(0).get("status"))
                      ? null
                      : rows.get(0);
                },
                r -> r != null);
    assertThat(((Number) failed.get("attempts")).intValue()).isEqualTo(1);
    assertThat(failed.get("next_attempt_at")).isNotNull();
    assertThat(handledCount("kernel_beta", BETA_ON_CREATED, item)).isZero();
    assertThat(reactions("kernel_beta", BETA_ON_CREATED, item)).isEmpty();

    await(Duration.ofSeconds(20))
        .untilAsserted(() ->
            assertThat(inbox("kernel_beta", BETA_ON_CREATED, item).get(0).get("status"))
                .isEqualTo("PROCESSED"));
    Map<String, Object> processed = inbox("kernel_beta", BETA_ON_CREATED, item).get(0);
    assertThat(toInstant(processed.get("processed_at")))
        .isAfterOrEqualTo(toInstant(failed.get("next_attempt_at")));
    assertThat(script.invocations(BETA_ON_CREATED, item)).isEqualTo(2);
    assertThat(handledCount("kernel_beta", BETA_ON_CREATED, item)).isEqualTo(1);
    assertThat(reactions("kernel_beta", BETA_ON_CREATED, item)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-KRN-165 K-63 a later event of the same aggregate waits while an earlier one is FAILED (exception); other aggregates continue")
  void failedBlocksSameAggregate() {
    assertFailedBlocks(Outcome.THROW);
  }

  @Test
  @DisplayName(
      "T-KRN-166 K-63 a Failure of kind UNAVAILABLE is FAILED, retried and blocks later events of the aggregate")
  void unavailableBlocksSameAggregate() {
    assertFailedBlocks(Outcome.UNAVAILABLE);
  }

  private void assertFailedBlocks(Outcome failure) {
    String blocked = fresh();
    String other = fresh();
    // attempt 1 and 2 fail (backoff 1 s, then 5 s), attempt 3 succeeds
    script.script(GAMMA_ON_STEPPED, blocked, failure, failure);

    commandBus.send(new AlphaPublishSteps(blocked, List.of(1, 2)));
    commandBus.send(new AlphaPublishSteps(other, List.of(1)));

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, blocked, 1))
              .isEqualTo("FAILED");
          assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, other)).containsExactly(1);
          assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, blocked, 2))
              .isEqualTo("RECEIVED");
        });
    assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, blocked)).isEmpty();

    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, blocked))
                .containsExactly(1, 2));
    assertThat(script.invocations(GAMMA_ON_STEPPED, blocked)).isEqualTo(4);
  }

  @Test
  @DisplayName(
      "T-KRN-167 K-64 a business Failure marks the row REJECTED with the error code, is not retried and does not block")
  void businessFailureRejected() {
    String item = fresh();
    script.script(GAMMA_ON_STEPPED, item, Outcome.REJECT);

    commandBus.send(new AlphaPublishSteps(item, List.of(1, 2)));

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1))
              .isEqualTo("REJECTED");
          assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 2))
              .isEqualTo("PROCESSED");
        });
    Map<String, Object> rejected = inboxRowOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1);
    assertThat(String.valueOf(rejected.get("last_error"))).contains(SUBSCRIBER_REJECTED_CODE);
    assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, item)).contains(2);
    Awaitility.await()
        .during(Duration.ofMillis(2500))
        .atMost(Duration.ofSeconds(4))
        .until(() ->
            script.invocations(GAMMA_ON_STEPPED, item) == 2
                && "REJECTED".equals(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1)));
  }

  @Test
  @DisplayName(
      "T-KRN-168 K-65 after max-attempts failures the row is DEAD and keeps blocking later events of the aggregate")
  void deadAfterMaxAttempts() {
    String item = fresh();
    script.script(
        GAMMA_ON_STEPPED, item, Outcome.THROW, Outcome.THROW, Outcome.THROW, Outcome.THROW);

    commandBus.send(new AlphaPublishSteps(item, List.of(1, 2)));

    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1))
                .isEqualTo("DEAD"));
    Map<String, Object> dead = inboxRowOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1);
    assertThat(((Number) dead.get("attempts")).intValue()).isEqualTo(MAX_ATTEMPTS);
    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(3))
        .until(() ->
            "RECEIVED".equals(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 2))
                && script.invocations(GAMMA_ON_STEPPED, item) == MAX_ATTEMPTS);
    assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, item)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-KRN-169 K-65 replaying a DEAD row (actuator endpoint) makes processing resume in order")
  void replayResumesInOrder() throws Exception {
    String item = fresh();
    script.script(GAMMA_ON_STEPPED, item, Outcome.THROW, Outcome.THROW, Outcome.THROW);

    commandBus.send(new AlphaPublishSteps(item, List.of(1, 2)));
    await(Duration.ofSeconds(40))
        .untilAsserted(() ->
            assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1))
                .isEqualTo("DEAD"));
    UUID eventId = (UUID) inboxRowOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1).get("event_id");

    HttpResponse<String> response =
        HTTP.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://localhost:"
                            + port
                            + "/actuator/inbox/kernel-gamma/"
                            + eventId
                            + "/"
                            + GAMMA_ON_STEPPED
                            + "/replay"))
                .header("X-Stub-User", UUID.randomUUID() + ";roles=ADMIN;mfa=true")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());

    assertThat(response.statusCode()).isBetween(200, 299);
    await(Duration.ofSeconds(15))
        .untilAsserted(() ->
            assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, item)).containsExactly(1, 2));
    assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 1)).isEqualTo("PROCESSED");
    assertThat(inboxStatusOfStep("kernel_gamma", GAMMA_ON_STEPPED, item, 2)).isEqualTo("PROCESSED");
  }

  @Test
  @DisplayName(
      "T-KRN-170 K-66 events published by a handler carry the incoming correlationId and causationId = incoming eventId")
  void handlerEventsInheritCorrelation() {
    UUID id = UUID.randomUUID();
    String item = id.toString();

    commandBus.send(new AlphaCreateItem(id, "caused", Mode.SUCCEED));

    await(Duration.ofSeconds(15))
        .untilAsserted(
            () -> assertThat(reactions("kernel_beta", BETA_ON_CREATED, item)).hasSize(1));
    Map<String, Object> incoming = alphaEvent(item);
    Map<String, Object> reaction = reactions("kernel_beta", BETA_ON_CREATED, item).get(0);
    assertThat(reaction.get("correlation_id")).isEqualTo(incoming.get("correlation_id"));
    assertThat(reaction.get("causation_id")).isEqualTo(incoming.get("event_id"));
  }

  @Test
  @DisplayName(
      "T-KRN-171 K-44 during event handling the MessageContext has the envelope's correlationId, causationId = eventId and a SYSTEM actor")
  void contextDuringHandling() {
    UUID id = UUID.randomUUID();
    String item = id.toString();

    commandBus.send(new AlphaCreateItem(id, "context", Mode.SUCCEED));

    await(Duration.ofSeconds(15))
        .until(() -> handledCount("kernel_beta", BETA_ON_CREATED, item) == 1);
    Map<String, Object> incoming = alphaEvent(item);
    UUID eventId = (UUID) incoming.get("event_id");
    MessageContext context =
        probe.context("handler:" + BETA_ON_CREATED + ":" + eventId).orElseThrow();
    assertThat(context.correlationId()).isEqualTo(incoming.get("correlation_id"));
    assertThat(context.causationId()).isEqualTo(eventId);
    assertThat(context.actor().type()).isEqualTo(ActorType.SYSTEM);
  }
}
