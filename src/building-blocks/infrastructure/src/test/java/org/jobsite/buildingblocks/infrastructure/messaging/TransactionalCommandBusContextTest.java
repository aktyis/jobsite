package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/** Q-BC01-P02: TransactionalCommandBus.send(command, context). */
class TransactionalCommandBusContextTest {

  private static final ModuleId A = new ModuleId("alpha");
  private static final ModuleId B = new ModuleId("beta");
  private static final UUID CORRELATION = new UUID(0, 7);
  private static final UUID CAUSATION = new UUID(0, 8);
  private static final Actor ADMIN =
      Actor.user(new UserAccountId(new UUID(0, 1)), Set.of(Role.ADMIN), true);

  record Ack() implements Command<Void> {}

  record Fail() implements Command<Void> {}

  record Nested() implements Command<Void> {}

  record Remote() implements Command<Void> {}

  /** Records begin/commit/rollback; no resources. */
  static final class RecordingTransactions extends AbstractPlatformTransactionManager {
    final List<String> log = new ArrayList<>();

    @Override
    protected Object doGetTransaction() {
      return new Object();
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
      log.add("begin");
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

  private final ExecutionScope scope = new ExecutionScope();
  private final RecordingTransactions transactions = new RecordingTransactions();
  private final AtomicReference<TransactionalCommandBus> bus = new AtomicReference<>();
  private final List<MessageContext> seen = new ArrayList<>();

  private static <C extends Command<Void>> CommandHandler<C, Void> command(
      Class<C> type, Supplier<Result<Void>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<Void> handle(C c) {
        return body.get();
      }
    };
  }

  private TransactionalCommandBus bus() {
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    beans.addBean(
        "alpha",
        new HandlerSet(
            A,
            List.of(
                command(Ack.class, this::record),
                command(Fail.class, () -> Result.failure(Error.conflict("ALPHA_FAILED", "No."))),
                command(
                    Nested.class,
                    () -> {
                      bus.get().send(new Remote());
                      return bus.get().send(new Ack(), MessageContext.system(CORRELATION, null));
                    })),
            List.of(),
            List.of()));
    beans.addBean(
        "beta",
        new HandlerSet(B, List.of(command(Remote.class, this::record)), List.of(), List.of()));
    HandlerRegistryProvider provider =
        new HandlerRegistryProvider(beans.getBeanProvider(HandlerSet.class), () -> Set.of(A, B));
    TransactionalCommandBus b =
        new TransactionalCommandBus(
            provider, transactions, scope, () -> ADMIN, () -> new UUID(0, 55));
    bus.set(b);
    return b;
  }

  private Result<Void> record() {
    seen.add(scope.current().context());
    return Result.success();
  }

  @Test
  @DisplayName("the handler runs in one transaction under the given context")
  void givenContext() {
    MessageContext context = MessageContext.system(CORRELATION, CAUSATION);

    Result<Void> result = bus().send(new Ack(), context);

    assertThat(result.isSuccess()).isTrue();
    assertThat(seen).containsExactly(context);
    assertThat(transactions.log).containsExactly("begin", "commit");
    assertThat(scope.current()).isNull();
  }

  @Test
  @DisplayName("a Failure rolls the transaction back and is returned (K-41)")
  void failureRollsBack() {
    Result<Void> result = bus().send(new Fail(), MessageContext.system(CORRELATION, CAUSATION));

    assertThat(result.isFailure()).isTrue();
    assertThat(transactions.log).containsExactly("begin", "rollback");
  }

  @Test
  @DisplayName("a plain send still uses the top-level context (current user, new correlation)")
  void plainSendUnchanged() {
    bus().send(new Ack());

    assertThat(seen).containsExactly(new MessageContext(new UUID(0, 55), null, ADMIN));
  }

  @Test
  @DisplayName("non-SYSTEM actor or null context is rejected before any transaction")
  void rejected() {
    TransactionalCommandBus b = bus();

    assertThatThrownBy(() -> b.send(new Ack(), new MessageContext(CORRELATION, null, ADMIN)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> b.send(new Ack(), null)).isInstanceOf(NullPointerException.class);
    assertThat(transactions.log).isEmpty();
  }

  @Test
  @DisplayName("inside a handler it throws; the nested cross-module send inherits (K-47)")
  void nestedRejected() {
    MessageContext outer = MessageContext.system(new UUID(0, 99), CAUSATION);

    assertThatThrownBy(() -> bus().send(new Nested(), outer))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("top-level only");
    assertThat(seen).containsExactly(outer);
  }
}
