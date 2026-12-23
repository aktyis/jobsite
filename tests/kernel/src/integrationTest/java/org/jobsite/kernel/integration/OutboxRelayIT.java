package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_AUDIT_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_ON_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.BETA_ON_STEPPED;
import static org.jobsite.kernel.integration.support.FixtureModules.GAMMA_ON_CREATED;
import static org.jobsite.kernel.integration.support.FixtureModules.GAMMA_ON_STEPPED;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishNotice;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishSteps;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Foundations §6.2 relay behaviours K-52 … K-55 (in-process transport, real PostgreSQL). */
class OutboxRelayIT extends KernelIntegrationTest {

  @Test
  @DisplayName(
      "T-KRN-156 K-52 outbox rows are delivered in position order (per aggregate, across sends)")
  void deliveredInPositionOrder() {
    String item = fresh();

    commandBus.send(new AlphaPublishSteps(item, List.of(1, 2, 3, 4, 5)));
    commandBus.send(new AlphaPublishSteps(item, List.of(6, 7, 8)));

    List<Integer> all = List.of(1, 2, 3, 4, 5, 6, 7, 8);
    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, item)).isEqualTo(all);
          assertThat(handledSteps("kernel_beta", BETA_ON_STEPPED, item)).isEqualTo(all);
        });
    List<Map<String, Object>> rows = outbox("kernel_alpha", item, "AlphaStepped");
    assertThat(rows)
        .extracting(r -> ((Number) r.get("position")).longValue())
        .isSorted()
        .doesNotHaveDuplicates();
    assertThat(inbox("kernel_gamma", GAMMA_ON_STEPPED, item))
        .extracting(r -> ((Number) r.get("source_position")).longValue())
        .containsExactlyElementsOf(
            rows.stream().map(r -> ((Number) r.get("position")).longValue()).toList());
  }

  @Test
  @DisplayName(
      "T-KRN-157 K-52 a failed delivery holds back later events of the same aggregate until the retry succeeds; other aggregates continue")
  void failedDeliveryHoldsAggregate() {
    String blocked = fresh();
    String other = fresh();
    String constraint = "k52_" + blocked.replace("-", "");
    // Delivery of `blocked` into kernel_gamma's inbox fails (the INSERT violates this check).
    jdbc.sql(
            "ALTER TABLE kernel_gamma.inbox ADD CONSTRAINT "
                + constraint
                + " CHECK (aggregate_id <> '"
                + blocked
                + "') NOT VALID")
        .update();
    try {
      commandBus.send(new AlphaPublishSteps(blocked, List.of(1, 2, 3)));
      commandBus.send(new AlphaPublishSteps(other, List.of(1, 2)));

      await(Duration.ofSeconds(15))
          .untilAsserted(() -> {
            assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, other)).containsExactly(1, 2);
            List<Map<String, Object>> rows = outbox("kernel_alpha", blocked);
            assertThat(((Number) rows.get(0).get("attempts")).intValue()).isGreaterThanOrEqualTo(1);
          });

      List<Map<String, Object>> rows = outbox("kernel_alpha", blocked);
      assertThat(rows).extracting(r -> r.get("status")).containsOnly("PENDING");
      long firstPosition = ((Number) rows.get(0).get("position")).longValue();
      assertThat(inboxForAggregate("kernel_gamma", blocked)).isEmpty();
      assertThat(inboxForAggregate("kernel_beta", blocked))
          .allSatisfy(r ->
              assertThat(((Number) r.get("source_position")).longValue()).isEqualTo(firstPosition));
    } finally {
      jdbc.sql("ALTER TABLE kernel_gamma.inbox DROP CONSTRAINT IF EXISTS " + constraint).update();
    }

    await(Duration.ofSeconds(60))
        .untilAsserted(() -> {
          assertThat(handledSteps("kernel_gamma", GAMMA_ON_STEPPED, blocked))
              .containsExactly(1, 2, 3);
          assertThat(outbox("kernel_alpha", blocked))
              .extracting(r -> r.get("status"))
              .containsOnly("PUBLISHED");
        });
    assertThat(handledSteps("kernel_beta", BETA_ON_STEPPED, blocked)).containsExactly(1, 2, 3);
    assertThat(inbox("kernel_gamma", GAMMA_ON_STEPPED, blocked)).hasSize(3);
    assertThat(inbox("kernel_beta", BETA_ON_STEPPED, blocked)).hasSize(3);
  }

  @Test
  @SuppressWarnings("try")
  @DisplayName(
      "T-KRN-158 K-53 the outbox row becomes PUBLISHED only after every subscriber inbox has it, exactly once per subscription")
  void publishedAfterAllInboxes() throws Exception {
    UUID id = UUID.randomUUID();
    String item = id.toString();

    try (HeldLock ignored = holdInboxes("kernel_gamma")) {
      commandBus.send(new AlphaCreateItem(id, "fan-out", Mode.SUCCEED));

      Awaitility.await()
          .during(Duration.ofMillis(800))
          .atMost(Duration.ofSeconds(3))
          .pollInterval(Duration.ofMillis(50))
          .until(() ->
              "PENDING".equals(outbox("kernel_alpha", item).get(0).get("status"))
                  && inboxForAggregate("kernel_gamma", item).isEmpty());
    }

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          Map<String, Object> row = outbox("kernel_alpha", item).get(0);
          assertThat(row.get("status")).isEqualTo("PUBLISHED");
          assertThat(row.get("published_at")).isNotNull();
        });
    assertThat(inbox("kernel_beta", BETA_ON_CREATED, item)).hasSize(1);
    assertThat(inbox("kernel_beta", BETA_AUDIT_CREATED, item)).hasSize(1);
    assertThat(inbox("kernel_gamma", GAMMA_ON_CREATED, item)).hasSize(1);
    assertThat(inboxForAggregate("kernel_beta", item)).hasSize(2);
    assertThat(inboxForAggregate("kernel_gamma", item)).hasSize(1);
  }

  @Test
  @DisplayName("T-KRN-159 K-54 an event type with no subscribers is marked PUBLISHED")
  void noSubscribersPublished() {
    String item = fresh();

    commandBus.send(new AlphaPublishNotice(item));

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          Map<String, Object> row = outbox("kernel_alpha", item, "AlphaNoticed").get(0);
          assertThat(row.get("status")).isEqualTo("PUBLISHED");
          assertThat(row.get("published_at")).isNotNull();
        });
    assertThat(inboxForAggregate("kernel_beta", item)).isEmpty();
    assertThat(inboxForAggregate("kernel_gamma", item)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-KRN-160 K-55 end to end, a published event reaches a subscriber handler within 1 s under no load")
  void endToEndWithinOneSecond() {
    UUID warmUp = UUID.randomUUID();
    commandBus.send(new AlphaCreateItem(warmUp, "warm-up", Mode.SUCCEED));
    await(Duration.ofSeconds(15))
        .until(() -> handledCount("kernel_gamma", GAMMA_ON_CREATED, warmUp.toString()) == 1);
    UUID id = UUID.randomUUID();

    commandBus.send(new AlphaCreateItem(id, "fast", Mode.SUCCEED));

    Awaitility.await()
        .atMost(Duration.ofSeconds(1))
        .pollInterval(Duration.ofMillis(10))
        .until(() -> handledCount("kernel_gamma", GAMMA_ON_CREATED, id.toString()) == 1);
  }
}
