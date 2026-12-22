package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.application.messaging.OutboxStore;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * P3-KERNEL-NONTX-QUERY: the opt-in query path without a transaction, against a recording
 * transaction manager (no database). The nested ask inside a real transaction is covered by {@code
 * NonTransactionalQueryIT}.
 */
class NonTransactionalQueryBusTest {

  private static final ModuleId A = new ModuleId("alpha");
  private static final ModuleId B = new ModuleId("beta");
  private static final UUID CORRELATION = new UUID(0, 55);
  private static final Actor ADMIN =
      Actor.user(new UserAccountId(new UUID(0, 1)), Set.of(Role.ADMIN), true);

  record Remote() implements Query<String> {}

  record Plain() implements Query<String> {}

  record RemoteThenRemote() implements Query<String> {}

  record RemoteThenPlain() implements Query<String> {}

  record RemoteThatPublishes() implements Query<String> {}

  record RemoteThatSends() implements Query<String> {}

  record RemoteThatThrows() implements Query<String> {}

  record Ping() implements Command<Void> {}

  @IntegrationEventType(name = "AlphaPinged", version = 1, aggregateType = "Alpha")
  record AlphaPinged(String aggregateId) implements IntegrationEvent {}

  /** Records begin/commit/rollback; binds no resources. */
  static final class RecordingTransactions extends AbstractPlatformTransactionManager {
    final List<String> log = new ArrayList<>();

    @Override
    protected Object doGetTransaction() {
      return new Object();
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
      log.add(definition.isReadOnly() ? "begin-read-only" : "begin");
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
      log.add("commit");
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
      log.add("rollback");
    }
  }

  /** What a handler saw. */
  record Seen(String query, boolean transaction, MessageContext context) {}

  private final ExecutionScope scope = new ExecutionScope();
  private final RecordingTransactions transactions = new RecordingTransactions();
  private final List<Seen> seen = new ArrayList<>();
  private final List<EventEnvelope<?>> appended = new ArrayList<>();
  private final OutboxStore store =
      new OutboxStore() {
        @Override
        public void append(ModuleId module, EventEnvelope<?> envelope) {
          appended.add(envelope);
        }

        @Override
        public List<OutboxRecord> fetchPending(ModuleId module, int limit) {
          return List.of();
        }

        @Override
        public void markPublished(ModuleId module, UUID eventId, Instant at) {}

        @Override
        public void markFailed(ModuleId module, UUID eventId, String error, Instant next) {}
      };
  private final OutboxEventPublisher alphaEvents =
      new OutboxEventPublisher(
          A,
          store,
          scope,
          Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), ZoneOffset.UTC),
          UUID::randomUUID,
          new MessagingSignals());
  private TransactionalQueryBus queryBus;
  private TransactionalCommandBus commandBus;

  private void buses() {
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean(
        "alpha",
        new HandlerSet(
            A,
            List.of(),
            List.of(
                remote(Remote.class, q -> record("remote")),
                remote(
                    RemoteThenRemote.class,
                    q -> {
                      record("outer");
                      return queryBus.ask(new Remote());
                    }),
                remote(
                    RemoteThenPlain.class,
                    q -> {
                      record("outer");
                      return queryBus.ask(new Plain());
                    }),
                remote(
                    RemoteThatPublishes.class,
                    q -> {
                      alphaEvents.publish(new AlphaPinged("a-1"));
                      return Result.success("published");
                    }),
                remote(
                    RemoteThatSends.class,
                    q -> {
                      commandBus.send(new Ping());
                      return Result.success("sent");
                    }),
                remote(
                    RemoteThatThrows.class,
                    q -> {
                      throw new IllegalArgumentException("remote call failed");
                    })),
            List.of()));
    beans.addBean(
        "beta",
        new HandlerSet(
            B,
            List.of(
                new CommandHandler<Ping, Void>() {
                  @Override
                  public Class<Ping> commandType() {
                    return Ping.class;
                  }

                  @Override
                  public Result<Void> handle(Ping command) {
                    return Result.success();
                  }
                }),
            List.of(
                new QueryHandler<Plain, String>() {
                  @Override
                  public Class<Plain> queryType() {
                    return Plain.class;
                  }

                  @Override
                  public Result<String> handle(Plain query) {
                    return record("plain");
                  }
                }),
            List.of()));
    HandlerRegistryProvider provider =
        new HandlerRegistryProvider(beans.getBeanProvider(HandlerSet.class), () -> Set.of(A, B));
    DataSource unused = new DriverManagerDataSource("jdbc:postgresql://unused.invalid/none");
    queryBus =
        new TransactionalQueryBus(
            provider, transactions, unused, scope, () -> ADMIN, () -> CORRELATION);
    commandBus =
        new TransactionalCommandBus(provider, transactions, scope, () -> ADMIN, UUID::randomUUID);
  }

  private Result<String> record(String name) {
    seen.add(
        new Seen(
            name,
            TransactionSynchronizationManager.isActualTransactionActive(),
            scope.current().context()));
    return Result.success(name);
  }

  private static <Q extends Query<String>> NonTransactionalQueryHandler<Q, String> remote(
      Class<Q> type, Function<Q, Result<String>> body) {
    return new NonTransactionalQueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<String> handle(Q query) {
        return body.apply(query);
      }
    };
  }

  @Test
  @DisplayName("a top-level ask of a NonTransactionalQueryHandler opens no transaction")
  void topLevelRunsWithoutTransaction() {
    buses();

    Result<String> result = queryBus.ask(new Remote());

    assertThat(result).isEqualTo(Result.success("remote"));
    assertThat(transactions.log).isEmpty();
    assertThat(seen).containsExactly(new Seen("remote", false, topLevelContext()));
    assertThat(scope.current()).isNull();
  }

  @Test
  @DisplayName("a plain query handler still runs in a read-only transaction that is rolled back")
  void plainQueryUnchanged() {
    buses();

    queryBus.ask(new Plain());

    assertThat(transactions.log).containsExactly("begin-read-only", "rollback");
    assertThat(seen).containsExactly(new Seen("plain", true, topLevelContext()));
  }

  @Test
  @DisplayName("K-42 EventPublisher.publish inside a query without a transaction throws")
  void publishThrows() {
    buses();

    assertThatThrownBy(() -> queryBus.ask(new RemoteThatPublishes()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("K-42");
    assertThat(appended).isEmpty();
    assertThat(scope.current()).isNull();
  }

  @Test
  @DisplayName("a command sent from a query without a transaction throws, as from any query")
  void sendThrows() {
    buses();

    assertThatThrownBy(() -> queryBus.ask(new RemoteThatSends()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("must not send commands");
    assertThat(transactions.log).isEmpty();
  }

  @Test
  @DisplayName("a top-level ask inside a transaction the bus did not open still throws (S6)")
  void foreignTransactionRejected() {
    buses();
    TransactionTemplate foreign = new TransactionTemplate(transactions);

    assertThatThrownBy(() -> foreign.executeWithoutResult(s -> queryBus.ask(new Remote())))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("did not open");
    assertThat(seen).isEmpty();
  }

  @Test
  @DisplayName("an exception of the handler propagates and leaves no frame behind")
  void exceptionPropagates() {
    buses();

    assertThatThrownBy(() -> queryBus.ask(new RemoteThatThrows()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("remote call failed");
    assertThat(scope.current()).isNull();
    assertThat(transactions.log).isEmpty();
  }

  @Test
  @DisplayName(
      "nested in a query without a transaction: runs without one, with the caller's context")
  void nestedInNonTransactionalCaller() {
    buses();

    queryBus.ask(new RemoteThenRemote());

    MessageContext context = topLevelContext();
    assertThat(seen)
        .containsExactly(new Seen("outer", false, context), new Seen("remote", false, context));
    assertThat(transactions.log).isEmpty();
  }

  @Test
  @DisplayName(
      "a plain query asked from a query without a transaction gets its own read-only transaction")
  void plainNestedInNonTransactionalCaller() {
    buses();

    queryBus.ask(new RemoteThenPlain());

    MessageContext context = topLevelContext();
    assertThat(seen)
        .containsExactly(new Seen("outer", false, context), new Seen("plain", true, context));
    assertThat(transactions.log).containsExactly("begin-read-only", "rollback");
  }

  private static MessageContext topLevelContext() {
    return new MessageContext(CORRELATION, null, ADMIN);
  }
}
