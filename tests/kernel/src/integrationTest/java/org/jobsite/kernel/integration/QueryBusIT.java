package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.DuplicateHandlersApplication;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaItemExists;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaQueryThatPublishes;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaQueryThatWrites;
import org.jobsite.kernel.integration.support.FixtureMessages.UnregisteredQuery;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.JdbcConnectionDetails;
import org.springframework.context.ConfigurableApplicationContext;

/** Foundations §5.5 K-40 (QueryBus) and K-42 against the JDBC TransactionalQueryBus. */
class QueryBusIT extends KernelIntegrationTest {

  @Autowired JdbcConnectionDetails connection;

  @Test
  @SuppressWarnings("try")
  @DisplayName(
      "T-KRN-181 K-40 two handlers for the same query type fail at startup with IllegalStateException")
  void duplicateQueryRegistrationFailsAtStartup() {
    try (ConfigurableApplicationContext started =
        DuplicateHandlersApplication.builder(connection, jdbc, false, false).run()) {
      assertThat(started.isActive()).isTrue();
    }

    Throwable thrown =
        catchThrowable(() -> {
          try (ConfigurableApplicationContext ignored =
              DuplicateHandlersApplication.builder(connection, jdbc, false, true).run()) {
            // must not start
          }
        });

    assertThat(thrown).isNotNull();
    assertThat(DuplicateHandlersApplication.causedByIllegalState(thrown))
        .as("IllegalStateException in the cause chain of %s", thrown)
        .isTrue();
  }

  @Test
  @DisplayName("T-KRN-140 K-40 QueryBus.ask routes the query to its registered handler")
  void routesToHandler() {
    UUID id = UUID.randomUUID();
    commandBus.send(new BetaCreateItem(id, Mode.SUCCEED));

    assertThat(queryBus.ask(new BetaItemExists(id))).isEqualTo(Result.success(true));
    assertThat(queryBus.ask(new BetaItemExists(UUID.randomUUID())))
        .isEqualTo(Result.success(false));
  }

  @Test
  @DisplayName("T-KRN-141 K-40 asking an unregistered query throws IllegalStateException")
  void unregisteredQuery() {
    assertThatThrownBy(() -> queryBus.ask(new UnregisteredQuery()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName(
      "T-KRN-142 K-42 ask runs in a read-only transaction: a write inside a query does not persist")
  void readOnlyTransaction() {
    UUID id = UUID.randomUUID();

    // Either the write fails inside the read-only transaction (exception) or it is not committed;
    // only the persisted state is asserted.
    var unused = catchThrowable(() -> queryBus.ask(new BetaQueryThatWrites(id)));

    assertThat(itemExists("kernel_beta", id)).isFalse();
  }

  @Test
  @DisplayName(
      "T-KRN-143 K-42 EventPublisher.publish inside a query handler throws IllegalStateException; no outbox row")
  void publishInsideQueryFails() {
    String key = fresh();

    Result<String> result = queryBus.ask(new BetaQueryThatPublishes(key));

    assertThat(result).isEqualTo(Result.success(IllegalStateException.class.getName()));
    assertThat(outbox("kernel_beta", key)).isEmpty();
  }
}
