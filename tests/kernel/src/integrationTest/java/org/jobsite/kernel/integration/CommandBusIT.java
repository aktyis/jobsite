package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.jobsite.kernel.integration.support.FixtureModules.ALPHA_REJECTED_CODE;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.DuplicateHandlersApplication;
import org.jobsite.kernel.integration.support.FixtureFailure;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishSteps;
import org.jobsite.kernel.integration.support.FixtureMessages.UnregisteredCommand;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.JdbcConnectionDetails;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Foundations §5.5 K-40, K-41 and §6.2 K-50, K-51 against the JDBC TransactionalCommandBus and the
 * transactional outbox.
 */
class CommandBusIT extends KernelIntegrationTest {

  @Autowired JdbcConnectionDetails connection;

  @Test
  @DisplayName("T-KRN-130 K-40 CommandBus.send routes the command to its registered handler")
  void routesToHandler() {
    UUID id = UUID.randomUUID();

    Result<UUID> result = commandBus.send(new AlphaCreateItem(id, "routed", Mode.SUCCEED));

    assertThat(result).isEqualTo(Result.success(id));
    assertThat(itemExists("kernel_alpha", id)).isTrue();
  }

  @Test
  @DisplayName("T-KRN-131 K-40 sending an unregistered command throws IllegalStateException")
  void unregisteredCommand() {
    assertThatThrownBy(() -> commandBus.send(new UnregisteredCommand()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @SuppressWarnings("try")
  @DisplayName(
      "T-KRN-132 K-40 two handlers for the same command type fail at startup with IllegalStateException")
  void duplicateRegistrationFailsAtStartup() {
    // control: the same composition without the duplicate starts
    try (ConfigurableApplicationContext started = duplicateApp(false).run()) {
      assertThat(started.isActive()).isTrue();
    }

    Throwable thrown =
        catchThrowable(() -> {
          try (ConfigurableApplicationContext ignored = duplicateApp(true).run()) {
            // must not start
          }
        });

    assertThat(thrown).isNotNull();
    assertThat(rootCause(thrown)).isInstanceOf(IllegalStateException.class);
  }

  private SpringApplicationBuilder duplicateApp(boolean duplicate) {
    return new SpringApplicationBuilder(DuplicateHandlersApplication.class)
        .profiles("local", "it")
        .properties(
            "spring.datasource.url=" + connection.getJdbcUrl(),
            "spring.datasource.username=" + connection.getUsername(),
            "spring.datasource.password=" + connection.getPassword(),
            "spring.flyway.enabled=false",
            "jobsite.security.mode=stub",
            "server.port=0",
            "kernel-fixture.duplicate=" + duplicate);
  }

  @Test
  @DisplayName("T-KRN-133 K-41 a Success commits the aggregate row and the outbox row together")
  void successCommits() {
    UUID id = UUID.randomUUID();

    commandBus.send(new AlphaCreateItem(id, "committed", Mode.SUCCEED));

    assertThat(itemExists("kernel_alpha", id)).isTrue();
    assertThat(outbox("kernel_alpha", id.toString(), "AlphaItemCreated")).hasSize(1);
  }

  @Test
  @DisplayName("T-KRN-134 K-41 a Failure rolls the transaction back and is returned unchanged")
  void failureRollsBackAndIsReturned() {
    UUID id = UUID.randomUUID();

    Result<UUID> result = commandBus.send(new AlphaCreateItem(id, "rejected", Mode.FAIL));

    assertThat(result.isFailure()).isTrue();
    assertThat(result.error().code()).isEqualTo(ALPHA_REJECTED_CODE);
    assertThat(itemExists("kernel_alpha", id)).isFalse();
  }

  @Test
  @DisplayName("T-KRN-135 K-41 an exception rolls the transaction back and propagates")
  void exceptionRollsBackAndPropagates() {
    UUID id = UUID.randomUUID();

    assertThatThrownBy(() -> commandBus.send(new AlphaCreateItem(id, "boom", Mode.THROW)))
        .isInstanceOf(FixtureFailure.class);
    assertThat(itemExists("kernel_alpha", id)).isFalse();
  }

  @Test
  @SuppressWarnings("try")
  @DisplayName(
      "T-KRN-136 K-50 after a successful send the outbox row carries the §6.1 envelope fields and status PENDING")
  void outboxRowAfterSuccess() throws Exception {
    UUID id = UUID.randomUUID();
    Instant before = Instant.now().minus(1, ChronoUnit.MINUTES);
    List<Map<String, Object>> rows;

    // Subscribers' inboxes are locked, so the relay cannot complete delivery: the row stays as
    // the command transaction committed it.
    try (HeldLock ignored = holdInboxes("kernel_beta", "kernel_gamma")) {
      commandBus.send(new AlphaCreateItem(id, "enveloped", Mode.SUCCEED));
      rows = outbox("kernel_alpha", id.toString());
    }

    assertThat(itemExists("kernel_alpha", id)).isTrue();
    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    MessageContext context = probe.context("command:" + id).orElseThrow();
    assertThat(row.get("status")).isEqualTo("PENDING");
    assertThat(row.get("event_id")).isInstanceOf(UUID.class);
    assertThat(row.get("event_type")).isEqualTo("AlphaItemCreated");
    assertThat(row.get("event_version")).isEqualTo(1);
    assertThat(row.get("aggregate_type")).isEqualTo("AlphaItem");
    assertThat(row.get("aggregate_id")).isEqualTo(id.toString());
    assertThat(row.get("correlation_id")).isEqualTo(context.correlationId());
    assertThat(toInstant(row.get("occurred_at")))
        .isAfter(before)
        .isBefore(Instant.now().plus(Duration.ofMinutes(1)));
    assertThat(String.valueOf(row.get("payload"))).contains(id.toString()).contains("enveloped");
  }

  @Test
  @DisplayName("T-KRN-137 K-50 one outbox row per published event, in publish order")
  void oneRowPerEvent() {
    String item = fresh();

    commandBus.send(new AlphaPublishSteps(item, List.of(1, 2, 3)));

    List<Map<String, Object>> rows = outbox("kernel_alpha", item, "AlphaStepped");
    assertThat(rows).hasSize(3);
    assertThat(rows)
        .extracting(r -> String.valueOf(r.get("payload")))
        .satisfiesExactly(
            p -> assertThat(p).containsPattern("\"step\"\\s*:\\s*1"),
            p -> assertThat(p).containsPattern("\"step\"\\s*:\\s*2"),
            p -> assertThat(p).containsPattern("\"step\"\\s*:\\s*3"));
    assertThat(rows).extracting(r -> r.get("event_id")).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName("T-KRN-138 K-51 after a failed send there is no outbox row and no aggregate change")
  void noOutboxAfterFailure() {
    UUID id = UUID.randomUUID();

    commandBus.send(new AlphaCreateItem(id, "rejected", Mode.FAIL));

    assertThat(outbox("kernel_alpha", id.toString())).isEmpty();
    assertThat(itemExists("kernel_alpha", id)).isFalse();
  }

  @Test
  @DisplayName(
      "T-KRN-139 K-51 after a throwing send there is no outbox row and no aggregate change")
  void noOutboxAfterException() {
    UUID id = UUID.randomUUID();

    assertThat(catchThrowable(() -> commandBus.send(new AlphaCreateItem(id, "boom", Mode.THROW))))
        .isInstanceOf(FixtureFailure.class);

    assertThat(outbox("kernel_alpha", id.toString())).isEmpty();
    assertThat(itemExists("kernel_alpha", id)).isFalse();
  }

  private static Throwable rootCause(Throwable t) {
    Throwable root = t;
    while (root.getCause() != null) {
      root = root.getCause();
    }
    return root;
  }
}
